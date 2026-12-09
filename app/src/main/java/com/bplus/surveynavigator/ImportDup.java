// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Duplicate-number handling for point imports: detection, renumbering, range checks. Pure logic, unit tested. */
public final class ImportDup {
    private ImportDup() {}

    public static boolean isNum(String s) { return s != null && s.matches("\\d+"); }

    public static Set<Integer> numSet(Iterable<String> names) {
        Set<Integer> out = new HashSet<>();
        for (String n : names) if (isNum(n)) out.add(Integer.parseInt(n));
        return out;
    }
    public static Set<Integer> existingNums(List<Store.SPoint> pts) {
        Set<Integer> out = new HashSet<>();
        for (Store.SPoint p : pts) if (isNum(p.name)) out.add(Integer.parseInt(p.name));
        return out;
    }
    public static int maxNum(List<Store.SPoint> pts) {
        int m = 0; for (Store.SPoint p : pts) if (isNum(p.name)) m = Math.max(m, Integer.parseInt(p.name));
        return m;
    }
    /** How many imported points carry a numeric name that already exists in the project. */
    public static int collisionCount(Importer.Result r, Set<Integer> existing) {
        int n = 0;
        for (Importer.Pt p : r.points) if (isNum(p.name) && existing.contains(Integer.parseInt(p.name))) n++;
        return n;
    }
    /** Imported points with a numeric name (these get renumbered as one sequence, in file order). */
    public static int numericCount(Importer.Result r) {
        int n = 0; for (Importer.Pt p : r.points) if (isNum(p.name)) n++;
        return n;
    }
    /** Would renumbering [start, start+count) hit any existing number? */
    public static boolean rangeCollides(int start, int count, Set<Integer> existing) {
        for (int i = start; i < start + count; i++) if (existing.contains(i)) return true;
        return false;
    }
    /** Renumbers every imported numeric point in file order, start, start+1... Returns how many. Non-numeric names untouched. */
    public static int renumber(List<Importer.Pt> pts, int start) {
        int n = 0;
        for (Importer.Pt p : pts) if (isNum(p.name)) { p.name = String.valueOf(start++); n++; }
        return n;
    }
}
