package com.bplus.surveynavigator;

import org.junit.Test;
import static org.junit.Assert.*;

public class KmzPropertiesTest {
    static final String FIXTURE="<kml xmlns='http://www.opengis.net/kml/2.2'><Document>"
        +"<Placemark><name>1,487.260 m²</name><Point><coordinates>.002,.002,0</coordinates><altitudeMode>relativeToGround</altitudeMode></Point>"
        +"<ExtendedData><Data name='رمز النقطة'><value>REF</value></Data></ExtendedData></Placemark>"
        +"<Placemark><name>مسار الاختبار</name><LineString><coordinates>.0025,.0005 .0035,.0005</coordinates></LineString>"
        +"<ExtendedData><SchemaData schemaUrl='#fixture'><SimpleData name='وصف'>  raw  </SimpleData></SchemaData></ExtendedData></Placemark>"
        +"<Placemark><name>Parcel 7</name><ExtendedData><Data name='المساحة المسجلة في الملف'><value>1,450 m²</value></Data></ExtendedData>"
        +"<Polygon><outerBoundaryIs><LinearRing><coordinates>0,.002 .004,.002 .004,.004 0,.004 0,.002</coordinates></LinearRing></outerBoundaryIs>"
        +"<innerBoundaryIs><LinearRing><coordinates>.0025,.0025 .0035,.0025 .0035,.0035 .0025,.0035 .0025,.0025</coordinates></LinearRing></innerBoundaryIs>"
        +"</Polygon></Placemark></Document></kml>";
    @Test public void literalNamesAttributesAndGeodesicsAreIndependent()throws Exception{
        Importer.Result r=KmzGeometry.read(FIXTURE);assertEquals(3,r.kmzFeatures.size());
        KmzFeature p=r.kmzFeatures.get(0),l=r.kmzFeatures.get(1),a=r.kmzFeatures.get(2);
        assertEquals("1,487.260 m²",p.source.name);assertEquals("relativeToGround",p.altitudeMode);assertEquals(0,p.altitude,0);assertTrue(Double.isNaN(p.area));
        assertEquals("  raw  ",l.source.fields.get(0).value);l.measure(r.lines);assertEquals(111.31949,l.length,.002);assertTrue(Double.isNaN(l.area));
        a.measure(r.lines);assertEquals(86163.5045,a.area,.1);assertEquals(1776.64056,a.length,.1);
        assertEquals("1,450 m²",a.source.fields.get(0).value);
    }
    @Test public void explicitlyClosedValidLineGetsAreaAndInvalidHoleWithholdsMeasurement()throws Exception{
        Importer.Result r=KmzGeometry.read(FIXTURE.replace(".0035,.0005</coordinates>",".0035,.0005 .0035,.0015 .0025,.0015 .0025,.0005</coordinates>")
            .replace(".0035,.0035 .0025,.0035 .0025,.0025",".0035,.0035 .0025,.0035"));
        KmzFeature l=r.kmzFeatures.get(1),p=r.kmzFeatures.get(2);l.measure(r.lines);p.measure(r.lines);
        assertEquals(KmzFeature.Type.LINE,l.type);assertTrue(l.closedLine);assertEquals(443.7875,l.length,.015);assertEquals(12309.07,l.area,.05);assertFalse(p.complete);assertTrue(Double.isNaN(p.area));assertTrue(Double.isNaN(p.length));
    }
    @Test public void missingClosingVertexAndSelfIntersectionsNeverBecomeAreas()throws Exception{
        for(String coordinates:new String[]{"0,0 .001,0 .001,.001 .00000001,0","0,0 .001,.001 .001,0 0,.001 0,0","0,0 .001,0 .002,0 0,0"}){
            Importer.Result r=KmzGeometry.read("<kml><Placemark><LineString><coordinates>"+coordinates+"</coordinates></LineString></Placemark></kml>");
            KmzFeature f=r.kmzFeatures.get(0);f.measure(r.lines);
            assertTrue(Double.isNaN(f.area));assertTrue(Double.isFinite(f.length));
        }
    }
    @Test public void selfIntersectingAndOutOfShellPolygonsWithholdMeasurement()throws Exception{
        Importer.Result r=KmzGeometry.read(FIXTURE.replace(".004,.002 .004,.004 0,.004",".004,.004 .004,.002 0,.004"));
        KmzFeature p=r.kmzFeatures.get(2);assertTrue(p.complete);p.measure(r.lines);assertTrue(Double.isNaN(p.area));
        r=KmzGeometry.read(FIXTURE.replace(".0025,.0025 .0035,.0025 .0035,.0035 .0025,.0035 .0025,.0025",".01,.01 .011,.01 .011,.011 .01,.011 .01,.01"));
        p=r.kmzFeatures.get(2);assertTrue(p.complete);p.measure(r.lines);assertTrue(Double.isNaN(p.area));
    }
    @Test public void metadataAfterGeometryPreservesExactSpacingAndIgnoresMarkup()throws Exception{
        Importer.Result r=KmzGeometry.read("<kml><Placemark><MultiGeometry><Point><coordinates>1,2</coordinates></Point><Point><coordinates>2,3</coordinates></Point></MultiGeometry>"
            +"<name>  &amp;  1 m²  </name><ExtendedData><Data name='s'><value><![CDATA[<b>17</b>]]></value></Data></ExtendedData></Placemark>"
            +"<description><Placemark><Point><coordinates>4,4</coordinates></Point></Placemark></description></kml>");
        assertEquals(2,r.kmzFeatures.size());assertSame(r.kmzFeatures.get(0).source,r.kmzFeatures.get(1).source);
        assertEquals("  &  1 m²  ",r.kmzFeatures.get(0).source.name);assertEquals("<b>17</b>",r.kmzFeatures.get(0).source.fields.get(0).value);
        assertTrue(Double.isNaN(r.kmzFeatures.get(0).altitude));
    }
}
