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
    private final List<Importer.Line> namedLines=new ArrayList<>();
    private final StringBuilder text=new StringBuilder();
    private int placemarkDepth=-1,captureDepth=-1,vertices,pointNumber;
    private int geomDepth=-1,polygonDepth=-1,dataDepth=-1;
    private String field,kind,value,title,key,mode;
    private KmzFeature.Source source;
    private List<double[]> coords;
    private Importer.Line outer;
    private final List<Importer.Line> holes=new ArrayList<>();
    private boolean polygonComplete,coordinateSeen,outerSeen;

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
        boolean accepted=standard(uri);String tag=accepted?local:("http://www.google.com/kml/ext/2.2".equals(uri)&&"altitudeMode".equals(local)?"gx:altitudeMode":"!");
        if(stack.isEmpty()&&!"kml".equals(tag))throw new SAXException("Not a KML document");
        if(stack.size()>=MAX_DEPTH)throw limit();
        String parent=stack.peek();stack.push(tag);int depth=stack.size();
        if("Placemark".equals(tag)&&placemarkDepth<0&&inDocument()){placemarkDepth=depth;source=new KmzFeature.Source();currentPoints.clear();return;}
        if(captureDepth>=0||placemarkDepth<0)return;
        if(depth==placemarkDepth+1&&"name".equals(tag)){capture(depth,tag);return;}
        if(depth==placemarkDepth+2&&"ExtendedData".equals(parent)&&"Data".equals(tag)){
            dataDepth=depth;key=attrs.getValue("name");title=null;value=null;return;
        }
        if(dataDepth>=0&&depth==dataDepth+1&&(tag.equals("value")||tag.equals("displayName"))){capture(depth,tag);return;}
        if(depth==placemarkDepth+3&&tag.equals("SimpleData")&&parent.equals("SchemaData")&&above(2).equals("ExtendedData")){
            key=attrs.getValue("name");capture(depth,tag);return;
        }
        if(tag.equals("Polygon")&&polygonDepth<0&&geomDepth<0&&directFeature()){
            polygonDepth=depth;outer=null;holes.clear();ringsInBoundary=0;polygonComplete=true;outerSeen=false;return;
        }
        if(polygonDepth>=0&&depth==polygonDepth+1&&(tag.equals("outerBoundaryIs")||tag.equals("innerBoundaryIs"))){
            if(tag.equals("outerBoundaryIs")){if(outerSeen)polygonComplete=false;outerSeen=true;}return;
        }
        if(geomDepth<0){
            boolean linearRing=tag.equals("LinearRing")&&((polygonDepth>=0&&depth==polygonDepth+2&&(parent.equals("outerBoundaryIs")||parent.equals("innerBoundaryIs")))||directFeature());
            if(linearRing||(polygonDepth<0&&(tag.equals("Point")||tag.equals("LineString"))&&directFeature())){
                geomDepth=depth;kind=tag;coords=null;coordinateSeen=false;mode="";
            }
        }else if(depth==geomDepth+1){
            if(tag.equals("coordinates")){if(coordinateSeen){coords=null;return;}coordinateSeen=true;capture(depth,tag);}
            else if(tag.equals("altitudeMode")||tag.equals("gx:altitudeMode"))capture(depth,"altitudeMode");
        }
    }
    private void capture(int depth,String what){captureDepth=depth;field=what;text.setLength(0);}
    private String above(int index){int i=0;for(String tag:stack)if(i++==index)return tag;return "";}
    private boolean inDocument(){
        for(String tag:stack)if(!tag.equals("Placemark")&&!tag.equals("Folder")&&!tag.equals("Document")&&!tag.equals("kml"))return false;
        return true;
    }
    private boolean directFeature(){
        int i=0;for(String tag:stack){if(i++==0)continue;if(i==stack.size()-placemarkDepth+1)return tag.equals("Placemark");if(!tag.equals("MultiGeometry"))return false;}return false;
    }
    @Override public void characters(char[] ch,int start,int count)throws SAXException {
        if(captureDepth<0||stack.size()!=captureDepth)return;
        if(count>MAX_DOCUMENT-text.length())throw limit();
        text.append(ch,start,count);
    }
    @Override public void endElement(String uri,String local,String q)throws SAXException {
        final int depth=stack.size();
        if(depth==captureDepth){
            String literal=text.toString();
            switch(field){
                case "name": source.name=literal;break;
                case "coordinates":coords=coordinates(literal);break;
                case "value":value=literal;break;
                case "displayName":title=literal;break;
                case "SimpleData":source.fields.add(new KmzFeature.Field(key==null?"":key,"",literal));break;
                case "altitudeMode":mode=literal.trim();break;
            }
            captureDepth=-1;text.setLength(0);
        }
        if(depth==dataDepth){source.fields.add(new KmzFeature.Field(key==null?"":key,title==null?"":title,value==null?"":value));dataDepth=-1;}
        if(depth==geomDepth){
            finishGeometry();geomDepth=-1;coords=null;
        }
        if(polygonDepth>=0&&depth==polygonDepth+1){
            // Every declared boundary must contain one supported, closed ring.
            if((stack.peek().equals("outerBoundaryIs")||stack.peek().equals("innerBoundaryIs"))&&ringsInBoundary!=1)polygonComplete=false;
            ringsInBoundary=0;
        }
        if(depth==polygonDepth){
            int start=result.lines.size();
            if(outer!=null){outer.sourceBoundary=holes.isEmpty()?0:1;result.lines.add(outer);namedLines.add(outer);}
            for(Importer.Line inner:holes){inner.sourceBoundary=2;result.lines.add(inner);}
            int count=result.lines.size()-start;
            if(count>0)result.kmzFeatures.add(new KmzFeature(KmzFeature.Type.POLYGON,source,start,count,polygonComplete&&outer!=null,Double.NaN,""));
            polygonDepth=-1;holes.clear();outer=null;
        }
        if(depth==placemarkDepth){
            String name=source.name==null?"":source.name, code=source.code();
            for(Importer.Pt p:currentPoints){String n=name.trim();p.name=n.isEmpty()?String.valueOf(++pointNumber):n;p.code=code;result.points.add(p);}
            for(Importer.Line l:namedLines)l.sourceName=name;
            namedLines.clear();
            currentPoints.clear();placemarkDepth=-1;source=null;
        }
        stack.pop();
    }
    private int ringsInBoundary;
    private void finishGeometry(){
        if(polygonDepth>=0)ringsInBoundary++;
        boolean ring=kind.equals("LinearRing");
        if(coords==null||coords.size()<(ring?3:kind.equals("Point")?1:2)||(kind.equals("Point")&&coords.size()!=1)){
            result.skipped++;if(polygonDepth>=0)polygonComplete=false;return;
        }
        if(kind.equals("Point")){
            double[] p=coords.get(0);
            result.kmzFeatures.add(new KmzFeature(KmzFeature.Type.POINT,source,result.points.size()+currentPoints.size(),1,true,p.length>2?p[2]:Double.NaN,mode));
            currentPoints.add(new Importer.Pt("",p[0],p[1],p.length>2?p[2]:0).hasZ(p.length>2));
            return;
        }
        if(ring&&coords.size()==3&&same(coords.get(0),coords.get(2))){result.skipped++;if(polygonDepth>=0)polygonComplete=false;return;}
        Importer.Line line=new Importer.Line();line.layer="KML";line.closed=ring;line.pts=coords;
        if(polygonDepth>=0){
            polygonComplete&=KmzFeature.ringClosed(coords);
            if(above(1).equals("outerBoundaryIs")&&outer==null)outer=line;else holes.add(line);
        }else{
            result.kmzFeatures.add(new KmzFeature(ring?KmzFeature.Type.OUTLINE:KmzFeature.Type.LINE,source,result.lines.size(),1,!ring||KmzFeature.ringClosed(coords),Double.NaN,""));
            result.lines.add(line);namedLines.add(line);
        }
    }
    private static boolean same(double[] a,double[] b){return a[0]==b[0]&&a[1]==b[1];}
    private List<double[]> coordinates(String value)throws SAXException {
        List<double[]> parsed=new ArrayList<>();java.util.regex.Matcher tokens=TOKEN.matcher(value);
        while(tokens.find()){
            if(tokens.end()-tokens.start()>160)return null;
            String[] parts=tokens.group().split(",",-1);
            try{
                if(parts.length<2||parts.length>3)throw new NumberFormatException();
                double lon=Double.parseDouble(parts[0]),lat=Double.parseDouble(parts[1]);
                if(!Double.isFinite(lon)||!Double.isFinite(lat)||Math.abs(lon)>180||Math.abs(lat)>90)throw new NumberFormatException();
                if(++vertices>MAX_VERTICES)throw limit();
                double z=Double.NaN;
                if(parts.length==3&&!parts[2].isEmpty())try{z=Double.parseDouble(parts[2]);}catch(NumberFormatException ignored){}
                parsed.add(Double.isFinite(z)?new double[]{lon,lat,z}:new double[]{lon,lat});
            }catch(NumberFormatException bad){return null;} // do not connect across an invalid vertex
        }
        return parsed;
    }
}
