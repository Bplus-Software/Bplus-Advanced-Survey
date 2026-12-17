// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.DeflaterOutputStream;

/** A4 station schedules, using Android to shape Arabic and lossless print-resolution pages. */
final class GradePdf {
    static final int FIRST_ROWS = 17, MORE_ROWS = 25;
    private static final int W = 595, H = 842, M = 45, WIDTH = W - 2 * M, SCALE = 3;
    private static final int INK = 0xff182a3a, SUB = 0xff45596b, BLUE = 0xff285e91,
            RULE = 0xffd6e0ea, TINT = 0xffe8f0f8, STRIPE = 0xfff6f9fc;
    final GradeStations grade;
    final boolean ar;
    final Canvas canvas;
    final Paint paint = new Paint();

    private GradePdf(GradeStations grade, boolean ar, Canvas canvas) {
        this.grade = grade; this.ar = ar; this.canvas = canvas;
    }

    private String t(String en, String a) { return ar ? a : en; }
    static String identifier(String s) { return "\u2066\u202d" + s + "\u202c\u2069"; }
    private String unit(BigDecimal v, boolean fixed, boolean signed) {
        return identifier(GradeStations.metres(v, fixed, signed, ar)) + t(" m", " م");
    }
    private void box(int x, int y, int w, int h, int color) {
        paint.setColor(color); canvas.drawRect(x, y, x + w, y + h, paint);
    }
    private void text(String value, int x, int y, int width, int size, int color, boolean bold, boolean leading) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color); p.setTextSize(size);
        p.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        p.setTextLocale(ar ? new Locale("ar") : Locale.US);
        StaticLayout l = StaticLayout.Builder.obtain(value, 0, value.length(), p, width)
                .setAlignment(leading ? Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_OPPOSITE)
                .setTextDirection(ar ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
                .setIncludePad(false).build();
        canvas.save(); canvas.translate(x, y); l.draw(canvas); canvas.restore();
    }
    private int column(boolean first) { return ar == first ? M + WIDTH / 2 : M; }
    private void field(boolean first, int y, String label, String value) {
        int x = column(first) + 5, w = WIDTH / 2 - 10;
        text(label, x, y, w, 10, SUB, false, true);
        text(value, x, y + 14, w, 12, INK, true, true);
        box(x, y + 31, w, 1, RULE);
    }
    private void metric(boolean first, String title, String detail, String direction, int y) {
        int x = column(first) + 10, w = WIDTH / 2 - 20;
        text(title, x, y, w, 11, SUB, false, true);
        text(detail, x, y + 18, w, 19, BLUE, true, true);
        if (!direction.isEmpty()) text(direction, x, y + 46, w, 10, SUB, false, true);
    }
    private void tableCell(boolean first, String s, int y, boolean strong, int color) {
        text(s, column(first) + 10, y, WIDTH / 2 - 20, 11, color, strong, first);
    }
    private void page(int index, int count) {
        boolean first = index == 0;
        canvas.drawColor(Color.WHITE);
        box(M, 40, WIDTH, 2, BLUE);
        text(identifier("B+"), M, 52, WIDTH, 13, BLUE, true, false);
        text(t("Grade calculator", "حساب الميول"), M, 53, WIDTH, 11, SUB, false, true);
        text(t("Station elevation report", "جدول المحطات والمناسيب"), M, 69, WIDTH, first ? 24 : 18, INK, true, true);
        box(M, first ? 106 : 98, WIDTH, 1, RULE);
        int headerY = 112;
        if (first) {
            text(t("Calculation inputs", "مدخلات الحساب"), M, 121, WIDTH, 14, INK, true, true);
            field(true, 146, t("Start elevation", "منسوب البداية"), unit(grade.start, true, false));
            field(false, 146, t("End elevation", "منسوب النهاية"), unit(grade.end, true, false));
            field(true, 185, t("Total horizontal length", "الطول الأفقي الكلي"), unit(grade.length, false, false));
            field(false, 185, t("Station interval", "المسافة بين المحطات"), unit(grade.interval, false, false));
            box(M, 231, WIDTH, 70, TINT);
            metric(true, t("Grade", "الميل"), identifier(grade.grade(ar)), grade.direction(ar), 239);
            metric(false, t("Elevation difference", "فرق المنسوب"), unit(grade.difference, true, true), "", 239);
            text(t("Stations", "المحطات"), M, 319, WIDTH, 14, INK, true, true);
            headerY = 342;
        }
        box(M, headerY, WIDTH, 25, TINT);
        tableCell(true, t("Station", "المحطة"), headerY + 6, true, BLUE);
        tableCell(false, t("Elevation (m)", "المنسوب (م)"), headerY + 6, true, BLUE);
        int from = first ? 0 : FIRST_ROWS + (index - 1) * MORE_ROWS;
        int to = Math.min(grade.size, from + (first ? FIRST_ROWS : MORE_ROWS));
        int y = headerY + 25;
        for (int i = from; i < to; i++, y += 22) {
            boolean start = i == 0, end = i == grade.size - 1;
            if ((i & 1) == 1) box(M, y, WIDTH, 22, STRIPE);
            String tag = start ? t("   Start", "   البداية") : end ? t("   End", "   النهاية") : "";
            tableCell(true, identifier(grade.chainage(i, ar)) + tag, y + 4, start || end, start || end ? BLUE : INK);
            tableCell(false, identifier(GradeStations.metres(grade.elevation(i), true, false, ar)), y + 4, start || end, start || end ? BLUE : INK);
            box(M, y + 21, WIDTH, 1, RULE);
        }
        if (to == grade.size && grade.lastInterval.compareTo(grade.interval) < 0) {
            text(t("Shorter final interval: ", "المسافة الأقصر إلى محطة النهاية: ")
                    + unit(grade.lastInterval, false, false), M, y + 6, WIDTH, 10, SUB, false, true);
        }
        box(M, 762, WIDTH, 1, RULE);
        text(t("Calculated elevations on a constant grade, not surveyed points.", "مناسيب محسوبة على ميل ثابت، وليست نقاطًا مرفوعة."), M, 770, WIDTH, 10, SUB, false, true);
        text(t("Page ", "صفحة ") + identifier(GradeStations.local(Integer.toString(index + 1), ar))
                + t(" of ", " من ") + identifier(GradeStations.local(Integer.toString(count), ar)), M, 787, WIDTH, 10, SUB, false, false);
        if (index == count - 1) SurveyReportFooter.draw(canvas, W, M);
    }

    static int pageCount(int rows) { return 1 + Math.max(0, rows - FIRST_ROWS + MORE_ROWS - 1) / MORE_ROWS; }

    static byte[] build(GradeStations grade, boolean ar) throws IOException {
        int count = pageCount(grade.size);
        int linkId = 3 + 3 * count;
        int[] offsets = new int[linkId + 1];
        ByteArrayOutputStream out = new ByteArrayOutputStream(200_000);
        ascii(out, "%PDF-1.4\n"); out.write(new byte[]{'%',(byte)0xe2,(byte)0xe3,(byte)0xcf,(byte)0xd3,'\n'});
        object(out, offsets, 1, "<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
        StringBuilder pages = new StringBuilder("<< /Type /Pages /Kids [");
        for (int i = 0; i < count; i++) pages.append(3 + 3 * i).append(" 0 R ");
        object(out, offsets, 2, pages.append("] /Count ").append(count).append(" >>\nendobj\n").toString());
        Bitmap bitmap = Bitmap.createBitmap(W * SCALE, H * SCALE, Bitmap.Config.ARGB_8888);
        try {
            Canvas c = new Canvas(bitmap); c.scale(SCALE, SCALE);
            GradePdf report = new GradePdf(grade, ar, c);
            for (int i = 0; i < count; i++) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Export cancelled");
                report.page(i, count);
                byte[] pixels = compress(bitmap);
                int p = 3 + 3 * i;
                String annots = i == count - 1 ? " /Annots [" + linkId + " 0 R]" : "";
                object(out, offsets, p, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + W + " " + H + "] /Resources << /XObject << /PageImage " + (p + 1) + " 0 R >> >> /Contents " + (p + 2) + " 0 R" + annots + " >>\nendobj\n");
                object(out, offsets, p + 1, "<< /Type /XObject /Subtype /Image /Width " + bitmap.getWidth() + " /Height " + bitmap.getHeight() + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode /Length " + pixels.length + " >>\nstream\n");
                out.write(pixels); ascii(out, "\nendstream\nendobj\n");
                String command = "q " + W + " 0 0 " + H + " 0 0 cm /PageImage Do Q\n";
                object(out, offsets, p + 2, "<< /Length " + command.length() + " >>\nstream\n" + command + "endstream\nendobj\n");
            }
        } finally { bitmap.recycle(); }
        object(out, offsets, linkId, SurveyReportFooter.annotation(W,H,M));
        int xref = out.size();
        ascii(out, "xref\n0 " + offsets.length + "\n0000000000 65535 f \n");
        for (int i = 1; i < offsets.length; i++) ascii(out, String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
        ascii(out, "trailer\n<< /Size " + offsets.length + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static byte[] compress(Bitmap b) throws IOException {
        int w = b.getWidth(); int[] row = new int[w]; byte[] rgb = new byte[w * 3];
        ByteArrayOutputStream pixels = new ByteArrayOutputStream(170_000);
        try (DeflaterOutputStream z = new DeflaterOutputStream(pixels)) {
            for (int y = 0; y < b.getHeight(); y++) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Export cancelled");
                b.getPixels(row, 0, w, 0, y, w, 1);
                for (int x = 0; x < w; x++) {
                    int v = row[x]; rgb[3 * x] = (byte)(v >> 16); rgb[3 * x + 1] = (byte)(v >> 8); rgb[3 * x + 2] = (byte)v;
                }
                z.write(rgb);
            }
        }
        return pixels.toByteArray();
    }
    private static void object(ByteArrayOutputStream b, int[] offsets, int id, String s) throws IOException {
        offsets[id] = b.size(); ascii(b, id + " 0 obj\n" + s);
    }
    private static void ascii(ByteArrayOutputStream b, String s) throws IOException { b.write(s.getBytes(StandardCharsets.US_ASCII)); }
}
