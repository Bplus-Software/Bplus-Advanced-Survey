package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class KmzImportTest {
    static final String KML = "<?xml version='1.0' encoding='UTF-8'?>"
            + "<kml xmlns='http://www.opengis.net/kml/2.2'><Document>"
            + "<Placemark><name>BM-42</name><Point><coordinates>46.7,24.7,620</coordinates></Point></Placemark>"
            + "<Placemark><name>Boundary</name><Polygon><outerBoundaryIs><LinearRing><coordinates>46.7,24.7 46.8,24.7 46.8,24.8 46.7,24.7</coordinates></LinearRing></outerBoundaryIs></Polygon></Placemark>"
            + "<NetworkLink><Link><href>https://example.invalid/other.kml</href></Link></NetworkLink></Document></kml>";
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    static byte[] archive(String... files) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(buf)) {
            for (int i=0;i<files.length;i+=2) {
                out.putNextEntry(new ZipEntry(files[i])); out.write(files[i+1].getBytes(StandardCharsets.UTF_8)); out.closeEntry();
            }
        }
        return buf.toByteArray();
    }
    private Importer.Result read(byte[] bytes) throws Exception {
        try { return KmzImport.read(new ByteArrayInputStream(bytes),tmp.getRoot()); }
        finally { assertEquals(0,tmp.getRoot().list().length); }
    }
    private void rejects(KmzImport.Reason reason, byte[] data) {
        assertEquals(reason,assertThrows(KmzImport.Failure.class,()->read(data)).reason);
    }
    @Test public void primaryWinsAndPreservesSupportedGeometry() throws Exception {
        Importer.Result r=read(archive("images/photo.png","inactive", "nested/other.kml","", "doc.kml",KML));
        assertTrue(r.geographic);assertEquals(1,r.points.size());assertEquals(1,r.lines.size());
        assertEquals("BM-42",r.points.get(0).name);assertTrue(r.points.get(0).hz);
        assertEquals(620,r.points.get(0).z,0);assertEquals(46.7,r.points.get(0).e,0);assertEquals(24.7,r.points.get(0).n,0);
        assertTrue(r.lines.get(0).closed);assertEquals(4,r.lines.get(0).pts.size());
    }
    @Test public void nestedSingleKmlAndCaseInsensitiveNames() throws Exception {
        assertEquals(1,read(archive("nested/MEASURED.KML",KML)).points.size());
        assertTrue(KmzImport.matches("map.1.KmZ",null));assertTrue(KmzImport.matches("opaque",KmzImport.MIME));
        assertFalse(KmzImport.matches("map.kmz.zip","application/zip"));
    }
    @Test public void noKmlAmbiguousKmlAndUnreadableArchive() throws Exception {
        rejects(KmzImport.Reason.NO_KML, archive("photo.png","unused"));
        rejects(KmzImport.Reason.MULTIPLE, archive("a.kml",KML,"b.kml",KML));
        rejects(KmzImport.Reason.MULTIPLE, archive("doc.kml",KML,"DOC.KML",KML));
        rejects(KmzImport.Reason.INVALID, "not a KMZ".getBytes(StandardCharsets.UTF_8));
    }
    @Test public void readsEveryNamespacedGeometryAndPreservesNamesWithoutInventingHeights() throws Exception {
        String xml="<k:kml xmlns:k='http://www.opengis.net/kml/2.2'><k:Folder><k:Placemark><k:MultiGeometry>"
                +"<k:Point><k:coordinates>46.7,24.7</k:coordinates></k:Point>"
                +"<k:Point><k:coordinates>46.72,24.75,0</k:coordinates></k:Point>"
                +"<k:LineString><k:coordinates>46.7,24.7 46.8,24.7</k:coordinates></k:LineString>"
                +"<k:Polygon><k:outerBoundaryIs><k:LinearRing><k:coordinates>46.7,24.7 46.8,24.7 46.8,24.8 46.7,24.7</k:coordinates></k:LinearRing></k:outerBoundaryIs>"
                +"<k:innerBoundaryIs><k:LinearRing><k:coordinates>46.73,24.73 46.75,24.73 46.75,24.74 46.73,24.73</k:coordinates></k:LinearRing></k:innerBoundaryIs></k:Polygon>"
                +"</k:MultiGeometry><k:name>1487.260 m²</k:name></k:Placemark></k:Folder></k:kml>";
        Importer.Result result=read(archive("doc.kml",xml));
        assertEquals(2,result.points.size());assertEquals(3,result.lines.size());assertEquals("1487.260 m²",result.points.get(0).name);
        assertFalse(result.points.get(0).hz);assertTrue(result.points.get(1).hz);assertEquals(0,result.points.get(1).z,0);
        assertFalse(result.lines.get(0).closed);assertTrue(result.lines.get(1).closed);assertTrue(result.lines.get(2).closed);
    }
    @Test public void declinesNonKmlAndDoesNotTurnInvalidCoordinatesIntoLines() throws Exception {
        rejects(KmzImport.Reason.INVALID,archive("doc.kml","<html/>"));
        Importer.Result result=read(archive("doc.kml","<kml><Placemark><LineString><coordinates>46,23 800,22 45,22</coordinates></LineString></Placemark></kml>"));
        assertEquals(0,result.lines.size());assertEquals(1,result.skipped);
    }
    @Test public void enforcesArchiveAndExpandedDocumentLimits() throws Exception {
        rejects(KmzImport.Reason.LIMIT, archive("doc.kml", " ".repeat(KmzImport.MAX_DOCUMENT + 1)));
        String[] many = new String[(KmzImport.MAX_ENTRIES + 1)*2];
        for (int i=0;i<many.length;i+=2) {many[i]="asset/"+i; many[i+1]="";}
        rejects(KmzImport.Reason.LIMIT,archive(many));
    }
}
