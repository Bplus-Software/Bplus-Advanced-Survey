// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.Locale;

/** Point readouts only; never used to store, calculate or export coordinates. */
final class NumberDisplay {
    static final String COORD = "coordDisplayDecimals", ELEVATION = "elevationDisplayDecimals";
    static final int AUTO = -1, MAX = 8;
    static int places(int value, int fallback) { return value >= 0 && value <= MAX ? value : fallback; }
    static String decimal(double value, int dp) {
        return String.format(Locale.US, "%." + dp + "f", value);
    }
    static String digits(String s, boolean ar) {
        if (!ar) return s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i=0;i<s.length();i++) {
            char c=s.charAt(i);
            b.append(c>='0' && c<='9' ? (char) ('٠'+c-'0') : c=='.' ? '٫' : c);
        }
        return b.toString();
    }
}
