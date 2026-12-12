// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** What the map draws next to a point: any of number / elevation / code (user picks, multi-select).
    Anything a point does not have is left out. Turning every field off hides labels entirely (device feedback
    Dec 10); with at least one field on, a point that has none of them still shows its number. */
public final class MapLabels {
    private MapLabels() {}

    public static boolean num(SharedPreferences p) { return p.getBoolean("labNum", true); }
    public static boolean z(SharedPreferences p) { return p.getBoolean("labZ", false); }
    public static boolean code(SharedPreferences p) { return p.getBoolean("labCode", false); }
    public static boolean vertical(SharedPreferences p) { return p.getBoolean("labVertical", false); }

    /** Selected parts present on this point, in number-elevation-code order; falls back to the name. */
    public static List<String> parts(Store.SPoint p, SharedPreferences prefs) {
        List<String> out = new ArrayList<>();
        if (num(prefs)) out.add(p.name);
        if (z(prefs) && p.hasZ) out.add(NumberDisplay.decimal(p.z, NumberDisplay.places(prefs.getInt(NumberDisplay.ELEVATION, 2), 2)));
        if (code(prefs) && p.code != null && !p.code.isEmpty()) out.add(p.code);
        if (out.isEmpty() && anySelected(prefs)) out.add(p.name);   // empty selection means NO label, not the number (device feedback Dec 10)
        return out;
    }

    private static boolean anySelected(SharedPreferences p) { return num(p) || z(p) || code(p); }

    /** Horizontal one-line label: parts joined with " · ". */
    public static String horizontal(Store.SPoint p, SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder();
        for (String s : parts(p, prefs)) { if (sb.length() > 0) sb.append(" \u00b7 "); sb.append(s); }
        return sb.toString();
    }
}
