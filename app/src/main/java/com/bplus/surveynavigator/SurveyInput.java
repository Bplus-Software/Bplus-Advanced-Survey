// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

final class SurveyInput {
    private SurveyInput() {}
    static double finite(String text) {
        double value = Double.parseDouble(text.trim());
        if (!Double.isFinite(value)) throw new NumberFormatException();
        return value;
    }
}
