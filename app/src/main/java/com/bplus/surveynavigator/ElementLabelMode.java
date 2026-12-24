// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.SharedPreferences;
import java.util.Locale;

/** Separate display-only choices for the project and temporary-file maps. */
enum ElementLabelMode {
    NAME, AREA, LENGTH, NAME_AREA, HIDE, NAME_LENGTH;
    static final String PROJECT = "projectElementLabelMode", PREVIEW = "previewElementLabelMode";
    static ElementLabelMode read(SharedPreferences prefs, String key) {
        try { return valueOf(prefs.getString(key, NAME.name())); }
        catch (IllegalArgumentException e) { return NAME; }
    }
    String title(Ui ui) {
        switch (this) {
            case AREA: return ui.t("Area", "المساحة");
            case LENGTH: return ui.t("Length", "الطول");
            case NAME_LENGTH: return ui.t("Name and length", "الاسم والطول");
            case NAME_AREA: return ui.t("Name and area", "الاسم والمساحة");
            case HIDE: return ui.t("Hide labels", "إخفاء التسميات");
            default: return ui.t("Name", "الاسم");
        }
    }
    ElementLabelMode withoutName() {
        switch(this){
            case NAME: return HIDE;
            case NAME_LENGTH: return LENGTH;
            case NAME_AREA: return AREA;
            default: return this;
        }
    }
    boolean names() { return this == NAME || this == NAME_AREA || this == NAME_LENGTH; }
    boolean areas() { return this == AREA || this == NAME_AREA; }
    String text(Ui ui, String name, double area, double length, boolean perimeter) {
        return text(ui,name,area,length,perimeter,false);
    }
    String text(Ui ui, String name, double area, double length, boolean perimeter,boolean estimated) {
        String prefix=estimated?"≈ ":"";
        String first = names() ? KmzPointLabels.shortName(name) : "", second = "";
        if (areas() && Double.isFinite(area) && area > 0) second = prefix + measure(area, ui.t("m²", "متر مربع"));
        if ((this == LENGTH || this == NAME_LENGTH) && Double.isFinite(length) && length > 0) {
            second = prefix + measure(length, ui.t("m", "م"));
            if (perimeter) second = ui.t(second + " perimeter", "المحيط: " + second);
        }
        return first.isEmpty() ? second : second.isEmpty() ? first : first + "\n" + second;
    }
    private static String measure(double n, String unit) { return String.format(Locale.US,"%,.2f %s",n,unit); }
}
