// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.pdf.PdfDocument;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** One-page vector plan PDF via the platform PdfDocument (approved Dec 12): same geometry and look as
    PrintPdf, but text goes through the platform text engine - Arabic shaping, RTL and mixed labels work,
    and text stays selectable/searchable in the emitted PDF (pdfium embeds font subsets; verified on-device
    in the upgrade checklist, not in the local sandbox). draw() is the testable core; build() is a thin
    PdfDocument wrapper around it. */
public final class PlanPdf {
    private PlanPdf() {}
    private static final double PT = 72.0 / 25.4;   // mm -> pt, same as PrintPdf

    /** Renders the plan page onto any Canvas sized paperWmm x paperHmm in points (y-down). */
    public static void draw(Canvas cv, List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target,
                            double paperWmm, double paperHmm, double scaleDen, String title) {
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
        for (Store.SText t : texts) { double[] ll = t.latLon(); double[] en = target.fromLatLon(ll[0], ll[1]);
            tc.add(en); tt.add(t.text); th.add(new double[]{t.h > 0 ? t.h : 1});
            minx = Math.min(minx, en[0]); maxx = Math.max(maxx, en[0]); miny = Math.min(miny, en[1]); maxy = Math.max(maxy, en[1]); }
        if (minx > maxx) { minx = 0; maxx = 1; miny = 0; maxy = 1; }
        double w = Math.max(maxx - minx, 1e-6), h = Math.max(maxy - miny, 1e-6);
        double margin = 15;   // mm
        double mmPerUnit = scaleDen > 0 ? 1000.0 / scaleDen : Math.min((paperWmm - 2 * margin) / w, (paperHmm - 2 * margin) / h);
        double ox = (paperWmm - w * mmPerUnit) / 2 - minx * mmPerUnit, oy = (paperHmm - h * mmPerUnit) / 2 - miny * mmPerUnit;

        cv.drawColor(Color.WHITE);
        final double phmm = paperHmm;
        java.util.function.DoubleFunction<Float> Y = ym -> (float) ((phmm * PT) - ym);   // math y-up -> canvas y-down
        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG); ln.setStyle(Paint.Style.STROKE); ln.setStrokeWidth(0.9f);
        ln.setStrokeCap(Paint.Cap.ROUND); ln.setStrokeJoin(Paint.Join.ROUND);
        for (int i = 0; i < lc.size(); i++) {
            int[] col = lcol.get(i); ln.setColor(Color.rgb(col[0], col[1], col[2]));
            List<double[]> xy = lc.get(i); Path path = new Path();
            for (int k = 0; k < xy.size(); k++) {
                float px = (float) ((ox + xy.get(k)[0] * mmPerUnit) * PT), py = Y.apply((float) ((oy + xy.get(k)[1] * mmPerUnit) * PT));
                if (k == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            if (lclosed.get(i)) path.close();
            cv.drawPath(path, ln);
        }
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG); fill.setColor(Color.BLACK); fill.setStyle(Paint.Style.FILL);
        Paint name = new Paint(Paint.ANTI_ALIAS_FLAG); name.setColor(Color.BLACK); name.setTextSize(8f);
        for (int i = 0; i < pc.size(); i++) {
            float x = (float) ((ox + pc.get(i)[0] * mmPerUnit) * PT), y = Y.apply((float) ((oy + pc.get(i)[1] * mmPerUnit) * PT));
            cv.drawRect(x - 1.6f, y - 1.6f, x + 1.6f, y + 1.6f, fill);   // small square marker
            cv.drawText(pts.get(i).name, x + 3, y - 3, name);
        }
        Paint txx = new Paint(Paint.ANTI_ALIAS_FLAG); txx.setColor(Color.BLACK);
        for (int i = 0; i < tc.size(); i++) {
            float x = (float) ((ox + tc.get(i)[0] * mmPerUnit) * PT), y = Y.apply((float) ((oy + tc.get(i)[1] * mmPerUnit) * PT));
            double fs = Math.max(4, th.get(i)[0] * mmPerUnit * PT);
            txx.setTextSize((float) Math.min(fs, 200));
            cv.drawText(tt.get(i), x, y, txx);
        }
        Paint meta = new Paint(Paint.ANTI_ALIAS_FLAG); meta.setColor(Color.BLACK); meta.setTextSize(9f);
        if (title != null && !title.isEmpty()) cv.drawText(title, (float) (margin * PT), (float) (9 * PT), meta);
        if (scaleDen > 0) cv.drawText("1:" + (int) scaleDen, (float) (margin * PT), (float) (phmm * PT - 8 * PT), meta);
    }

    /** One-page PDF. Device/emulator path: pdfium does the emission (not exercisable in the local sandbox). */
    public static byte[] build(List<Store.SPoint> pts, List<Store.SLine> lines, List<Store.SText> texts, Crs target,
                               double paperWmm, double paperHmm, double scaleDen, String title) {
        int pw = (int) Math.round(paperWmm * PT), ph = (int) Math.round(paperHmm * PT);
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(pw, ph, 1).create());
        draw(page.getCanvas(), pts, lines, texts, target, paperWmm, paperHmm, scaleDen, title);
        doc.finishPage(page);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try { doc.writeTo(bos); } catch (java.io.IOException e) { /* ByteArrayOutputStream never throws */ }
        doc.close();
        return bos.toByteArray();
    }
}
