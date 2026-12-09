// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;
import static org.junit.Assert.*;
import org.junit.Test;

/** Name matching on import: DXF ATTRIB labels, the max(1 m, 6 x median label height) radius,
    byte-exact matched names, and numeric fallbacks with no invented prefix (approved Dec 10). */
public class NameMatchTest {
    private static String dxf(String ents) { return "0\nSECTION\n2\nENTITIES\n" + ents + "0\nENDSEC\n0\nEOF\n"; }
    private static String point(String layer, double x, double y) {
        return "0\nPOINT\n8\n" + layer + "\n10\n" + x + "\n20\n" + y + "\n30\n0\n";
    }

    @Test public void attribNamesPointLikeText() {
        // a DXF exported with names as block ATTRIBs must match exactly like TEXT (his MxDraw export path)
        String d = dxf(point("SurveyPoint", 530600, 2367560)
            + "0\nATTRIB\n8\nName\n10\n530600.5\n20\n2367560.5\n40\n0.3\n1\nBM7\n");
        Importer.Result r = Importer.parseDxf(d);
        assertEquals(1, r.points.size());
        assertEquals("BM7", r.points.get(0).name);   // byte-exact, no prefix
        assertTrue(r.texts.isEmpty());               // consumed by the match
    }

    @Test public void tallLabelsWidenRadius() {
        // label height 0.5 -> radius max(1, 6*0.5) = 3 m: a label 2.5 m off still names its point
        String d = dxf(point("SurveyPoint", 530600, 2367560)
            + "0\nTEXT\n8\nName\n10\n530602.5\n20\n2367560\n40\n0.5\n1\nA1\n");
        Importer.Result r = Importer.parseDxf(d);
        assertEquals("A1", r.points.get(0).name);
    }

    @Test public void shortLabelsKeepOneMetreRadius() {
        // label height 0.1 -> radius max(1, 0.6) = 1 m: a label 1.5 m off must NOT match
        String d = dxf(point("SurveyPoint", 530600, 2367560)
            + "0\nTEXT\n8\nName\n10\n530601.5\n20\n2367560\n40\n0.1\n1\nFAR\n");
        Importer.Result r = Importer.parseDxf(d);
        assertEquals("1", r.points.get(0).name);     // numeric fallback, not the far label
        assertEquals(1, r.texts.size());             // unmatched label stays as text
    }

    @Test public void numericFallbackHasNoPrefix() {
        String d = dxf(point("SurveyPoint", 530600, 2367560) + point("SurveyPoint", 530610, 2367560) + point("SurveyPoint", 530620, 2367560));
        Importer.Result r = Importer.parseDxf(d);
        assertEquals(3, r.points.size());
        for (Importer.Pt p : r.points) { assertFalse(p.name.startsWith("P")); assertTrue(p.name.matches("\\d+")); }
        assertEquals("1", r.points.get(0).name); assertEquals("2", r.points.get(1).name); assertEquals("3", r.points.get(2).name);
    }

    @Test public void hisFileShapeMatchesAcrossLayers() {
        // his real DWG: points on SurveyPoint, labels on Name at up to 0.6 m, height 0.3 -> radius 1.8 m; duplicate names stay duplicated
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) sb.append(point("SurveyPoint", 530600 + i * 5, 2367560));
        for (int i = 0; i < 4; i++) sb.append("0\nTEXT\n8\nName\n10\n").append(530600 + i * 5 + 0.6).append("\n20\n2367560\n40\n0.3\n1\n").append(i % 2 == 0 ? "1" : "2").append('\n');
        Importer.Result r = Importer.parseDxf(dxf(sb.toString()));
        assertEquals(4, r.points.size());
        assertEquals("1", r.points.get(0).name); assertEquals("2", r.points.get(1).name);
        assertEquals("1", r.points.get(2).name); assertEquals("2", r.points.get(3).name);
        assertTrue(r.texts.isEmpty());
    }

    @Test public void matchedNameIsByteExact() {
        String d = dxf(point("P", 530600, 2367560) + "0\nTEXT\n8\nName\n10\n530600.2\n20\n2367560\n40\n0.3\n1\nBM-12A\n");
        Importer.Result r = Importer.parseDxf(d);
        assertEquals("BM-12A", r.points.get(0).name);
    }
}
