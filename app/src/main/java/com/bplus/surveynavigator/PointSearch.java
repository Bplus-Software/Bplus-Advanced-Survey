// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Project-only search. Nothing leaves the device. */
final class PointSearch {
    static final int NAME = 0, COORD = 1, Z = 2, CODE = 3;
    static final int BOTH = 0, EAST = 1, NORTH = 2;
    static final int EXACT = 0, PREFIX = 1, SUFFIX = 2;
    private static final java.util.regex.Pattern FRAGMENT = java.util.regex.Pattern.compile("(?:[+-]?(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\\.[0-9]{0,12})?|\\.[0-9]{1,12})");
    private static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            int d = Character.digit(c, 10);
            b.append(d >= 0 ? (char) ('0' + d) : c == '\u2212' ? '-' : c == '\u066B' ? '.' : c == '\u066C' ? ',' : c == '\u00A0' ? ' ' : c);
        }
        return b.toString();
    }
    private static String name(String s) { return digits(Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFKC)).trim().toLowerCase(Locale.ROOT); }
    private static BigDecimal number(String s) {
        s = digits(s).trim();
        if (s.length() > 40 || !s.matches("[+-]?(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\\.[0-9]{1,12})?")) throw new IllegalArgumentException();
        return new BigDecimal(s.replace(",", ""));
    }
    private static BigDecimal[] pair(String input) {
        String s = input.trim();
        String[] pieces = s.split("\\s*[;؛،]\\s*|\\s*,\\s+|\\s+", -1);
        if (pieces.length == 2) return new BigDecimal[]{number(pieces[0]), number(pieces[1])};
        BigDecimal[] best = null;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ',') {
            BigDecimal[] next;
            try { next = new BigDecimal[]{number(s.substring(0, i)), number(s.substring(i + 1))}; }
            catch (IllegalArgumentException e) { continue; }
            if (best != null) throw new IllegalArgumentException();
            best = next;
        }
        // Do not treat a single valid grouped number as a pair.
        if (best != null && !s.matches("[+-]?[0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]+)?")) return best;
        throw new IllegalArgumentException();
    }
    private static boolean atPrecision(double x, BigDecimal q, int defaultPrecision) {
        if (!Double.isFinite(x)) return false;
        int dp = q.scale() == 0 ? defaultPrecision : q.scale();
        return BigDecimal.valueOf(x).setScale(dp, RoundingMode.HALF_UP).compareTo(q) == 0;
    }
    static double[] inProject(Store.SPoint p, Crs active) {
        if (active.key.equals(p.crs)) return new double[]{p.e,p.n};
        double[] ll = p.latLon(); return active.fromLatLon(ll[0],ll[1]);
    }
    /** The live modes use stored/project coordinates, not the chosen display precision. */
    static List<Store.SPoint> findLive(List<Store.SPoint> points, Crs active, int mode, String input, int legacyProjectedDp) {
        String q = digits(input).trim();
        if (q.isEmpty() || mode == NAME) return find(points, active, mode, q, legacyProjectedDp);
        ArrayList<Store.SPoint> exact = new ArrayList<>(), partial = new ArrayList<>();
        if (mode == CODE) {
            String token = name(q);
            for (Store.SPoint p : points) {
                String code = name(p.code);
                if (code.equals(token)) exact.add(p);
                else if (code.contains(token)) partial.add(p);
            }
        } else {
            if (q.length() > 90) throw new IllegalArgumentException();
            int dp = mode == Z ? 2 : active.geographic ? 7 : legacyProjectedDp;
            if (mode == COORD && !FRAGMENT.matcher(q).matches()) {
                // Complete pasted pair, in the same axis order as before. A grouped single number wins.
                return find(points, active, COORD, q, legacyProjectedDp);
            }
            if (!FRAGMENT.matcher(q).matches() || q.length() > 40) throw new IllegalArgumentException();
            String fragment = q.replace(",", "").replaceFirst("^\\+", "");
            BigDecimal value = fragment.startsWith(".") || fragment.endsWith(".") ? null : new BigDecimal(fragment);
            for (Store.SPoint p : points) {
                int score;
                if (mode == Z) {
                    if (!p.hasZ) continue;
                    score = liveScore(p.z, value, fragment, dp);
                } else {
                    double[] en = inProject(p, active);
                    score = Math.max(liveScore(en[0], value, fragment, dp), liveScore(en[1], value, fragment, dp));
                }
                if (score == 2) exact.add(p);
                else if (score == 1) partial.add(p);
            }
        }
        exact.addAll(partial); return exact;
    }

    private static int liveScore(double value, BigDecimal query, String fragment, int dp) {
        if (!Double.isFinite(value)) return 0;
        BigDecimal raw = BigDecimal.valueOf(value);
        BigDecimal rounded = raw.setScale(dp, RoundingMode.HALF_UP);
        if (query != null && (raw.compareTo(query) == 0 || rounded.compareTo(query) == 0)) return 2;
        return containsFragment(raw.toPlainString(), fragment) || containsFragment(rounded.toPlainString(), fragment) ? 1 : 0;
    }

    static boolean showsFragment(String value, String input) {
        String fragment=digits(input).trim();
        return FRAGMENT.matcher(fragment).matches() && containsFragment(value,fragment.replace(",","").replaceFirst("^\\+",""));
    }

    static boolean containsFragment(String value, String fragment) {
        int dot = value.indexOf('.');
        if (fragment.indexOf('.') >= 0 || fragment.startsWith("-") || dot < 0) return value.contains(fragment);
        return value.substring(0, dot).contains(fragment) || value.substring(dot + 1).contains(fragment);
    }

    static List<Store.SPoint> find(List<Store.SPoint> points, Crs active, int mode, String q, int projectedDecimals) {
        return find(points,active,mode,q,projectedDecimals,BOTH,EXACT);
    }
    static List<Store.SPoint> find(List<Store.SPoint> points, Crs active, int mode, String q, int projectedDecimals, int axis, int match) {
        if (q.trim().isEmpty()) return points;
        ArrayList<Store.SPoint> result = new ArrayList<>();
        if (mode == NAME) {
            String target = name(q); ArrayList<Store.SPoint> partial = new ArrayList<>();
            for (Store.SPoint p : points) { String n = name(p.name); if (n.equals(target)) result.add(p); else if (n.contains(target)) partial.add(p); }
            result.addAll(partial); return result;
        }
        if (q.length() > 90) throw new IllegalArgumentException();
        if (mode == Z) {
            BigDecimal z = number(q); for (Store.SPoint p : points) if (p.hasZ && atPrecision(p.z,z,2)) result.add(p);
        } else if (axis != BOTH) {
            int index = axis == EAST ? 0 : 1, dp = active.geographic ? 7 : projectedDecimals;
            if (match == EXACT) {
                BigDecimal exact = number(q);
                for (Store.SPoint p : points) if (atPrecision(inProject(p,active)[index],exact,dp)) result.add(p);
            } else {
                String token = digits(q).trim();
                if (token.length() > 40 || !FRAGMENT.matcher(token).matches()) throw new IllegalArgumentException();
                String fragment = token.replace(",", "").replaceFirst("^\\+", "");
                boolean decimal = fragment.indexOf('.') >= 0;
                if (decimal && dp == 0) return result;
                for (Store.SPoint p : points) {
                    double value = inProject(p,active)[index];
                    if (!Double.isFinite(value)) continue;
                    BigDecimal rounded = BigDecimal.valueOf(value).setScale(dp,RoundingMode.HALF_UP);
                    String formatted = decimal ? rounded.toPlainString() : rounded.toBigInteger().toString();
                    if (match == PREFIX ? formatted.startsWith(fragment) : formatted.endsWith(fragment)) result.add(p);
                }
            }
        } else {
            BigDecimal[] en = pair(q); int dp = active.geographic ? 7 : projectedDecimals;
            for (Store.SPoint p : points) {
                double[] v = inProject(p,active);
                if (atPrecision(v[active.geographic ? 1 : 0],en[0],dp) && atPrecision(v[active.geographic ? 0 : 1],en[1],dp)) result.add(p);
            }
        }
        return result;
    }
}
