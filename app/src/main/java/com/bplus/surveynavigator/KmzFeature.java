// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;
import net.sf.geographiclib.*;
import org.locationtech.jts.geom.*;

/** One source geometry. Separate geometry children can share a Placemark's literal metadata. */
final class KmzFeature {
    enum Type { POINT, LINE, POLYGON, OUTLINE }
    static final class Field {
        final String key,title,value;
        Field(String key,String title,String value){this.key=key;this.title=title;this.value=value;}
    }
    static final class Source {
        String name=null;
        final List<Field> fields=new ArrayList<>();
        String code(){
            String result="";
            for(Field f:fields)if("code".equalsIgnoreCase(f.key.trim())&&!f.value.trim().isEmpty()){
                if(!result.isEmpty()&&!result.equals(f.value))return "";
                result=f.value;
            }
            return result;
        }
    }
    final Type type;
    final Source source;
    final int start,count; // POINT indexes the point list; remaining types index the outline list
    final boolean complete;
    final double altitude;
    final String altitudeMode;
    double length=Double.NaN,area=Double.NaN;
    boolean closedLine;
    KmzFeature(Type type,Source source,int start,int count,boolean complete,double altitude,String altitudeMode){
        this.type=type;this.source=source;this.start=start;this.count=count;this.complete=complete;this.altitude=altitude;this.altitudeMode=altitudeMode;
    }
    void measure(List<Importer.Line> lines){
        if(type==Type.POINT||!complete)return;
        if(type==Type.LINE||type==Type.OUTLINE){
            double distance=0;
            List<double[]> pts=lines.get(start).pts;
            for(int i=1;i<pts.size();i++){
                double[] a=pts.get(i-1),b=pts.get(i);
                distance+=Geodesic.WGS84.Inverse(a[1],a[0],b[1],b[0],GeodesicMask.DISTANCE).s12;
            }
            if(Double.isFinite(distance))length=distance;
            // KML LineString can explicitly return to its starting horizontal point.
            // Do not close gaps or infer holes; this remains a line in the source.
            closedLine=ringClosed(pts);
            if(!closedLine)return;
        }
        // Validate in a local unwrapped lon/lat frame; withhold measurements for geometry
        // too wide, too polar, or not fully supported by this topology check.
        GeometryFactory factory=new GeometryFactory();
        LinearRing shell=null;LinearRing[] holes=new LinearRing[count-1];
        double anchor=lines.get(start).pts.get(0)[0],baseLat=lines.get(start).pts.get(0)[1];
        try {
            for(int i=0;i<count;i++){
                List<double[]> pts=lines.get(start+i).pts;
                if(!ringClosed(pts))return;
                Coordinate[] ring=new Coordinate[pts.size()];
                for(int j=0;j<ring.length;j++){
                    double[] v=pts.get(j);double d=Math.IEEEremainder(v[0]-anchor,360);
                    if(Math.abs(d)>10||Math.abs(v[1]-baseLat)>10||Math.abs(v[1])>=80)return;
                    ring[j]=new Coordinate(d,v[1]);
                }
                LinearRing r=factory.createLinearRing(ring);if(i==0)shell=r;else holes[i-1]=r;
            }
            if(!factory.createPolygon(shell,holes).isValid())return;
        }catch(IllegalArgumentException ex){return;}
        double surface=0,boundary=0;
        for(int i=0;i<count;i++){
            PolygonArea calc=new PolygonArea(Geodesic.WGS84,false);
            List<double[]> pts=lines.get(start+i).pts;
            for(int j=0;j<pts.size()-1;j++){double[] p=pts.get(j);calc.AddPoint(p[1],p[0]);}
            PolygonResult value=calc.Compute(false,true);
            surface+=(i==0?1:-1)*Math.abs(value.area);boundary+=value.perimeter;
        }
        if(Double.isFinite(surface)&&surface>0&&Double.isFinite(boundary)){area=surface;length=boundary;}
    }
    static boolean ringClosed(List<double[]> pts){
        if(pts.size()<4)return false;
        double[] a=pts.get(0),b=pts.get(pts.size()-1);return (a[0]==b[0]||Math.abs(a[0]-b[0])==360)&&a[1]==b[1];
    }
}
