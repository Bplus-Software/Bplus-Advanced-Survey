// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.io.*;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.ext.DefaultHandler2;

/** The KMZ document reader recognizes every supported geometry inside each Placemark. */
final class KmzGeometry extends DefaultHandler2 {
    private static final java.util.regex.Pattern TOKEN=java.util.regex.Pattern.compile("\\S+");
    private static final String KML="http://www.opengis.net/kml/2.2";
    private static final int MAX_DEPTH=64,MAX_VERTICES=100_000,MAX_DOCUMENT=KmzImport.MAX_DOCUMENT;
    private final Deque<String> stack=new ArrayDeque<>();
    private final Importer.Result result=new Importer.Result();
    private final List<Importer.Pt> currentPoints=new ArrayList<>();
    private final StringBuilder text=new StringBuilder();
    private int placemarkDepth=-1,captureDepth=-1,vertices,pointNumber;
    private String name,field,kind;

    static Importer.Result read(String xml) throws IOException {
        KmzGeometry parser=new KmzGeometry();
        try {
            SAXParserFactory factory=SAXParserFactory.newInstance();factory.setNamespaceAware(true);
            XMLReader reader=factory.newSAXParser().getXMLReader();
            reader.setFeature("http://xml.org/sax/features/external-general-entities",false);
            reader.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
            reader.setProperty("http://xml.org/sax/properties/lexical-handler",parser);
            reader.setEntityResolver(parser);reader.setContentHandler(parser);reader.setErrorHandler(parser);
            reader.parse(new InputSource(new StringReader(xml)));
            parser.result.geographic=true;return parser.result;
        } catch (SAXException e) {
            if(e.getException() instanceof KmzImport.Failure)throw (KmzImport.Failure)e.getException();
            throw new KmzImport.Failure(KmzImport.Reason.INVALID);
        } catch (javax.xml.parsers.ParserConfigurationException e) {throw new IOException("KML reader unavailable",e);}
    }
    private static boolean standard(String uri){return uri.isEmpty()||KML.equals(uri)||"http://earth.google.com/kml/2.0".equals(uri)||"http://earth.google.com/kml/2.1".equals(uri);}
    @Override public void startDTD(String n,String publicId,String systemId)throws SAXException{throw new SAXException("DTD not allowed");}
    @Override public InputSource resolveEntity(String publicId,String systemId)throws SAXException{throw new SAXException("External entity not allowed");}
    @Override public void error(SAXParseException e)throws SAXException{throw e;}
    @Override public void fatalError(SAXParseException e)throws SAXException{throw e;}
    private static SAXException limit(){return new SAXException(new KmzImport.Failure(KmzImport.Reason.LIMIT));}

    @Override public void startElement(String uri,String local,String q,Attributes attrs)throws SAXException {
        boolean accepted=standard(uri);String tag=accepted?local:"!";
        if(stack.isEmpty()&&!"kml".equals(tag))throw new SAXException("Not a KML document");
        if(stack.size()>=MAX_DEPTH)throw limit();
        String parent=stack.peek();stack.push(tag);int depth=stack.size();
        if("Placemark".equals(tag)&&placemarkDepth<0){placemarkDepth=depth;name="";currentPoints.clear();return;}
        if(captureDepth>=0||placemarkDepth<0)return;
        if(depth==placemarkDepth+1&&"name".equals(tag)){captureDepth=depth;field=tag;text.setLength(0);return;}
        if(!"coordinates".equals(tag))return;
        final boolean directGeometry=("Point".equals(parent)||"LineString".equals(parent)||"LinearRing".equals(parent));
        if(!directGeometry)return;
        // Read only Placemark geometry, never markup in descriptions or extended data.
        for(String container:stack){
            if("Placemark".equals(container))break;
            if(!Arrays.asList("coordinates","Point","LineString","LinearRing","outerBoundaryIs","innerBoundaryIs","Polygon","MultiGeometry").contains(container))return;
        }
        captureDepth=depth;field=tag;kind=parent;text.setLength(0);
    }
    @Override public void characters(char[] ch,int start,int count)throws SAXException {
        if(captureDepth<0||stack.size()!=captureDepth)return;
        if(count>MAX_DOCUMENT-text.length())throw limit();
        text.append(ch,start,count);
    }
    @Override public void endElement(String uri,String local,String q)throws SAXException {
        int depth=stack.size();
        if(depth==captureDepth){
            if("name".equals(field))name=text.toString().trim();
            else addGeometry(kind,text.toString());
            captureDepth=-1;text.setLength(0);
        }
        if(depth==placemarkDepth){
            for(Importer.Pt p:currentPoints){p.name=name.isEmpty()?String.valueOf(++pointNumber):name;result.points.add(p);}
            currentPoints.clear();placemarkDepth=-1;
        }
        stack.pop();
    }
    private void addGeometry(String kind,String value)throws SAXException {
        List<double[]> coords=new ArrayList<>();
        java.util.regex.Matcher tokens=TOKEN.matcher(value);
        while(tokens.find()){
            if(tokens.end()-tokens.start()>160){result.skipped++;return;}
            String[] parts=tokens.group().split(",",-1);
            try{
                if(parts.length<2||parts.length>3)throw new NumberFormatException();
                double lon=Double.parseDouble(parts[0]),lat=Double.parseDouble(parts[1]);
                if(!Double.isFinite(lon)||!Double.isFinite(lat)||Math.abs(lon)>180||Math.abs(lat)>90)throw new NumberFormatException();
                if(++vertices>MAX_VERTICES)throw limit();
                double z=Double.NaN;
                if(parts.length==3&&!parts[2].isEmpty())try{z=Double.parseDouble(parts[2]);}catch(NumberFormatException ignored){}
                coords.add(Double.isFinite(z)?new double[]{lon,lat,z}:new double[]{lon,lat});
            }catch(NumberFormatException bad){result.skipped++;return;} // do not connect across an invalid vertex
        }
        if("Point".equals(kind)){
            if(coords.size()!=1){result.skipped++;return;}double[] p=coords.get(0);
            currentPoints.add(new Importer.Pt("",p[0],p[1],p.length>2?p[2]:0).hasZ(p.length>2));
            return;
        }
        boolean closed="LinearRing".equals(kind);
        if(coords.size()<(closed?3:2)){result.skipped++;return;}
        if(closed){double[] first=coords.get(0),last=coords.get(coords.size()-1);if(coords.size()==3&&first[0]==last[0]&&first[1]==last[1]){result.skipped++;return;}}
        Importer.Line line=new Importer.Line();line.layer="KML";line.closed=closed;line.pts=coords;result.lines.add(line);
    }
}
