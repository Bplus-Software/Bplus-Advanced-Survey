// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Duplicate-number handling for point imports: detection, renumbering, range checks. Pure logic, unit tested. */
public final class ImportDup {
    private ImportDup() {}

    public static boolean isNum(String s) {
        if (s == null || !s.matches("\\d+")) return false;
        try { Integer.parseInt(s); return true; }
        catch (NumberFormatException ex) { return false; } // preserve long survey IDs as names
    }

    public static boolean validRange(int start, int count) {
        return start > 0 && count >= 0 && (long)start + count - 1 <= Integer.MAX_VALUE;
    }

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
        if (!validRange(start, count)) return true;
        for (int offset = 0; offset < count; offset++) if (existing.contains(start + offset)) return true;
        return false;
    }
    /** Renumbers every imported numeric point in file order, start, start+1... Returns how many. Non-numeric names untouched. */
    public static int renumber(List<Importer.Pt> pts, int start) {
        int count = 0;
        for (Importer.Pt p : pts) if (isNum(p.name)) count++;
        if (!validRange(start, count)) throw new IllegalArgumentException("Invalid renumbering range");
        int n = 0;
        for (Importer.Pt p : pts) if (isNum(p.name)) { p.name = String.valueOf(start + n); n++; }
        return n;
    }
}
