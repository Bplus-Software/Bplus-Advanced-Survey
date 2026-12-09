// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.Inflater;

/** Best-effort vector PDF import (approved Dec 9): path operators (m l c v y h re) from plain or FlateDecode
    content streams become polylines on a "PDF" layer, in millimetres from the page origin (1 pt = 25.4/72 mm).
    Curves are tessellated. Text, images, clipping, shading and Type-3 fonts are out of scope for v1. */
final class PdfImport {
    private PdfImport() { }

    static final double PT2MM = 25.4 / 72;

    /** Extract polylines (mm) from a PDF file's bytes. Empty when nothing vector is found. */
    static List<Importer.Line> parse(byte[] pdf) {
        List<Importer.Line> out = new ArrayList<>();
        for (byte[] stream : streams(pdf)) out.addAll(paths(new String(stream, java.nio.charset.StandardCharsets.ISO_8859_1)));
        return out;
    }

    /** All stream bodies: FlateDecode ones inflated, unfiltered ones raw. */
    static List<byte[]> streams(byte[] pdf) {
        List<byte[]> out = new ArrayList<>();
        String head = new String(pdf, java.nio.charset.StandardCharsets.ISO_8859_1);
        int pos = 0;
        while (true) {
            int s = head.indexOf("stream", pos); if (s < 0) break;
            int start = s + 6;
            if (start < head.length() && head.charAt(start) == '\r') start++;
            if (start < head.length() && head.charAt(start) == '\n') start++;
            int e = head.indexOf("endstream", start); if (e < 0) break;
            int dictFrom = Math.max(0, s - 4000);
            boolean flate = head.substring(dictFrom, s).contains("FlateDecode");
            byte[] raw = java.util.Arrays.copyOfRange(pdf, start, e);
            if (flate) {
                try {
                    Inflater inf = new Inflater(); inf.setInput(raw);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream(); byte[] buf = new byte[8192];
                    while (!inf.finished()) { int n = inf.inflate(buf); if (n == 0 && inf.needsInput()) break; bos.write(buf, 0, n); }
                    inf.end(); out.add(bos.toByteArray());
                } catch (Exception ignored) { }
            } else out.add(raw);
            pos = e + 9;
        }
        return out;
    }

    /** Parse one content stream into polylines (mm). Graphics state: CTM stack via q/Q/cm. */
    static List<Importer.Line> paths(String cs) {
        List<Importer.Line> out = new ArrayList<>();
        double[][] ctm = new double[32][6]; int depth = 0; ctm[0] = new double[]{1, 0, 0, 1, 0, 0};
        List<double[]> cur = null; List<List<double[]>> sub = new ArrayList<>();
        List<String> toks = tokenize(cs); List<Double> num = new ArrayList<>();
        for (int i = 0; i < toks.size(); i++) {
            String t = toks.get(i);
            Double d = num(t);
            if (d != null) { num.add(d); continue; }
            switch (t) {
                case "q": if (depth < 31) { System.arraycopy(ctm[depth], 0, ctm[depth + 1], 0, 6); depth++; } num.clear(); break;
                case "Q": if (depth > 0) depth--; num.clear(); break;
                case "cm": if (num.size() >= 6) { double[] m = new double[6]; for (int k = 0; k < 6; k++) m[k] = num.get(num.size() - 6 + k); ctm[depth] = mul(ctm[depth], m); } num.clear(); break;
                case "m": if (num.size() >= 2) { cur = new ArrayList<>(); sub.add(cur); cur.add(xf(ctm[depth], num.get(num.size() - 2), num.get(num.size() - 1))); } num.clear(); break;
                case "l": if (num.size() >= 2 && cur != null) cur.add(xf(ctm[depth], num.get(num.size() - 2), num.get(num.size() - 1))); num.clear(); break;
                case "h": if (cur != null && cur.size() > 1) cur.add(cur.get(0)); num.clear(); break;
                case "re": if (num.size() >= 4) {
                        double x = num.get(num.size() - 4), y = num.get(num.size() - 3), w = num.get(num.size() - 2), h = num.get(num.size() - 1);
                        cur = new ArrayList<>(); sub.add(cur);
                        cur.add(xf(ctm[depth], x, y)); cur.add(xf(ctm[depth], x + w, y)); cur.add(xf(ctm[depth], x + w, y + h)); cur.add(xf(ctm[depth], x, y + h)); cur.add(xf(ctm[depth], x, y));
                    } num.clear(); break;
                case "c": case "v": case "y":   // bezier: tessellate with the cubic's control points
                    if (cur != null && !cur.isEmpty()) {
                        int need = t.equals("c") ? 6 : 4;
                        if (num.size() >= need) {
                            double[] p0 = cur.get(cur.size() - 1);
                            double x1, y1, x2, y2, x3, y3;
                            if (t.equals("c")) { x1 = num.get(num.size() - 6); y1 = num.get(num.size() - 5); x2 = num.get(num.size() - 4); y2 = num.get(num.size() - 3); x3 = num.get(num.size() - 2); y3 = num.get(num.size() - 1); }
                            else if (t.equals("v")) { x1 = p0[0]; y1 = p0[1]; x2 = num.get(num.size() - 4); y2 = num.get(num.size() - 3); x3 = num.get(num.size() - 2); y3 = num.get(num.size() - 1); }
                            else { x1 = num.get(num.size() - 4); y1 = num.get(num.size() - 3); x2 = num.get(num.size() - 2); y2 = num.get(num.size() - 1); x3 = x2; y3 = y2; }
                            double[] q0 = inv(ctm[depth], p0);
                            for (int k = 1; k <= 6; k++) {
                                double u = k / 6.0, mu = 1 - u;
                                double bx = mu*mu*mu*q0[0] + 3*mu*mu*u*x1 + 3*mu*u*u*x2 + u*u*u*x3;
                                double by = mu*mu*mu*q0[1] + 3*mu*mu*u*y1 + 3*mu*u*u*y2 + u*u*u*y3;
                                cur.add(xf(ctm[depth], bx, by));
                            }
                        }
                    } num.clear(); break;
                case "S": case "s": case "f": case "F": case "f*": case "B": case "B*": case "b": case "b*": case "n":
                    if (t.equals("s") || t.equals("b") || t.equals("b*")) { if (cur != null && cur.size() > 1) cur.add(cur.get(0)); }
                    for (List<double[]> p2 : sub) emit(out, p2);
                    cur = null; sub = new ArrayList<>(); num.clear(); break;
                default: num.clear(); break;
            }
        }
        for (List<double[]> p2 : sub) emit(out, p2);
        return out;
    }

    private static void emit(List<Importer.Line> out, List<double[]> p2) {
        if (p2 == null || p2.size() < 2) return;
        Importer.Line l = new Importer.Line(); l.layer = "PDF";
        double[] a = p2.get(0), b = p2.get(p2.size() - 1);
        l.closed = p2.size() > 2 && Math.abs(a[0] - b[0]) < 1e-9 && Math.abs(a[1] - b[1]) < 1e-9;
        l.pts.addAll(p2); out.add(l);
    }
    private static Double num(String t) {
        try { return Double.parseDouble(t); } catch (Exception e) { return null; }
    }
    private static double[] xf(double[] m, double x, double y) { return new double[]{(m[0] * x + m[2] * y + m[4]) * PT2MM, (m[1] * x + m[3] * y + m[5]) * PT2MM}; }
    private static double[] inv(double[] m, double[] p) {   // screen mm back to user space, for bezier endpoints already transformed
        double det = m[0] * m[3] - m[1] * m[2]; if (Math.abs(det) < 1e-12) return new double[]{p[0], p[1]};
        double x = p[0] / PT2MM, y = p[1] / PT2MM;
        return new double[]{(m[3] * (x - m[4]) - m[2] * (y - m[5])) / det, (-m[1] * (x - m[4]) + m[0] * (y - m[5])) / det};
    }
    private static double[] mul(double[] a, double[] b) {
        return new double[]{a[0] * b[0] + a[1] * b[2], a[0] * b[1] + a[1] * b[3], a[2] * b[0] + a[3] * b[2], a[2] * b[1] + a[3] * b[3], a[4] * b[0] + a[5] * b[2] + b[4], a[4] * b[1] + a[5] * b[3] + b[5]};
    }
    static List<String> tokenize(String cs) {
        List<String> out = new ArrayList<>(); StringBuilder cur = new StringBuilder();
        for (int i = 0; i < cs.length(); i++) {
            char ch = cs.charAt(i);
            if (ch == '%') { while (i < cs.length() && cs.charAt(i) != '\n') i++; }
            else if (Character.isWhitespace(ch)) { if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); } }
            else if ("[]<>()/".indexOf(ch) >= 0) {   // delimiters: skip strings/arrays/dicts as single tokens
                if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); }
                if (ch == '(') { int d = 1; while (i + 1 < cs.length() && d > 0) { i++; if (cs.charAt(i) == '(') d++; else if (cs.charAt(i) == ')') d--; else if (cs.charAt(i) == '\\') i++; } }
                else if (ch == '<' && i + 1 < cs.length() && cs.charAt(i + 1) == '<') { out.add("<<"); i++; }
                else if (ch == '>' && i + 1 < cs.length() && cs.charAt(i + 1) == '>') { out.add(">>"); i++; }
                else if (ch == '<') { while (i + 1 < cs.length() && cs.charAt(i + 1) != '>') i++; i++; }
                else if (ch == '/') { StringBuilder nm = new StringBuilder(); while (i + 1 < cs.length() && !Character.isWhitespace(cs.charAt(i + 1)) && "[]<>()/".indexOf(cs.charAt(i + 1)) < 0) nm.append(cs.charAt(++i)); }
            }
            else cur.append(ch);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
}
