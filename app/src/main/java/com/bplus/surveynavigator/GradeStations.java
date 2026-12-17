// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;

/** A constant grade in metres, using decimal chainages to keep the terminal station exact. */
final class GradeStations {
    static final int MAX_ROWS = 1001;
    static final int START = 0, END = 1, LENGTH = 2, INTERVAL = 3;
    static final int INVALID = 0, NON_POSITIVE = 1, TOO_MANY = 2;
    static final class InputError extends IllegalArgumentException {
        final int field, reason;
        InputError(int field, int reason) { this.field = field; this.reason = reason; }
    }
    final BigDecimal start, end, length, interval, difference, slope, lastInterval;
    final int size;

    private GradeStations(BigDecimal a, BigDecimal b, BigDecimal l, BigDecimal i) {
        start = a; end = b; length = l; interval = i;
        BigDecimal count = l.divide(i, 0, RoundingMode.CEILING).add(BigDecimal.ONE);
        if (count.compareTo(BigDecimal.valueOf(MAX_ROWS)) > 0) throw new InputError(INTERVAL, TOO_MANY);
        size = count.intValueExact();
        difference = b.subtract(a);
        slope = difference.movePointRight(2).divide(l, MathContext.DECIMAL128);
        lastInterval = l.subtract(station(size - 2));
    }

    static GradeStations calculate(String[] values) {
        BigDecimal[] n = new BigDecimal[4];
        for (int i = 0; i < n.length; i++) n[i] = parse(values[i], i);
        return new GradeStations(n[START], n[END], n[LENGTH], n[INTERVAL]);
    }

    private static BigDecimal parse(String raw, int field) {
        String s = raw == null ? "" : raw.trim();
        if (s.length() > 20) throw new InputError(field, INVALID);
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            int n = Character.digit(c, 10);
            b.append(n >= 0 ? (char) ('0' + n) : c == '٫' ? '.' : c == '−' ? '-' : c);
        }
        if (!b.toString().matches("[+-]?(?:[0-9]{1,9}(?:\\.[0-9]{0,3})?|\\.[0-9]{1,3})"))
            throw new InputError(field, INVALID);
        BigDecimal value = new BigDecimal(b.toString());
        if (field >= LENGTH && value.signum() <= 0) throw new InputError(field, NON_POSITIVE);
        return value;
    }

    BigDecimal station(int row) {
        if (row < 0 || row >= size) throw new IndexOutOfBoundsException();
        return row == size - 1 ? length : interval.multiply(BigDecimal.valueOf(row));
    }

    BigDecimal elevation(int row) {
        if (row == 0) return start;
        BigDecimal s = station(row);
        return row == size - 1 ? end : start.add(difference.multiply(s).divide(length, MathContext.DECIMAL128));
    }

    String chainage(int row, boolean ar) {
        BigDecimal[] parts = station(row).divideAndRemainder(BigDecimal.valueOf(1000));
        String metres = parts[1].stripTrailingZeros().toPlainString();
        int dot = metres.indexOf('.');
        int digits = dot < 0 ? metres.length() : dot;
        return local(parts[0].toBigIntegerExact().toString() + "+" + "000".substring(digits) + metres, ar);
    }

    static String local(String s, boolean ar) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toCharArray()) b.append(c == '-' ? '−' : ar && c >= '0' && c <= '9' ? (char) ('٠' + c - '0') : ar && c == '.' ? '٫' : c);
        return b.toString();
    }

    static String metres(BigDecimal n, boolean fixed, boolean signed, boolean ar) {
        BigDecimal v = n.setScale(3, RoundingMode.HALF_UP);
        if (!fixed) v = v.stripTrailingZeros();
        return local((signed && v.signum() > 0 ? "+" : "") + v.toPlainString(), ar);
    }

    String grade(boolean ar) {
        BigDecimal v = slope.setScale(2, RoundingMode.HALF_UP);
        if (v.signum() == 0 && slope.signum() != 0)
            v = slope.round(new MathContext(2, RoundingMode.HALF_UP)).stripTrailingZeros();
        return local((v.signum() > 0 ? "+" : "") + v.toPlainString(), ar) + (ar ? "٪" : "%");
    }

    String direction(boolean ar) {
        if (difference.signum() > 0) return ar ? "صاعد" : "Rising";
        if (difference.signum() < 0) return ar ? "هابط" : "Falling";
        return ar ? "أفقي" : "Level";
    }

    byte[] csv(boolean ar) {
        StringBuilder b = new StringBuilder(size * 22);
        b.append('\ufeff').append(ar ? "المحطة,المنسوب (م)" : "Station,Elevation (m)").append("\r\n");
        for (int row = 0; row < size; row++)
            b.append(chainage(row, false)).append(',').append(elevation(row).setScale(3, RoundingMode.HALF_UP).toPlainString()).append("\r\n");
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }
}
