// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.ArrayList;
import java.util.List;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.osmdroid.views.Projection;
import org.osmdroid.util.GeoPoint;

/** A display anchor and measurements; does not alter source geometry. Coordinates are latitude/longitude. */
final class ElementLabelGeometry {
    private static final GeometryFactory FACTORY=new GeometryFactory();
    final GeoPoint onShape;
    final double area,length;
    final boolean perimeter;
    private final Interior surface;
    ElementLabelGeometry(GeoPoint a,double ar,double len,boolean p){this(a,ar,len,p,null);}
    private ElementLabelGeometry(GeoPoint a,double ar,double len,boolean p,Interior s){onShape=a;area=ar;length=len;perimeter=p;surface=s;}
    boolean hasInterior(){return surface!=null;}
    boolean fits(Projection pr,android.graphics.Rect screen){return fits(pr,screen,false);}
    boolean fits(Projection pr,android.graphics.Rect screen,boolean fromScreen){
        return surface!=null&&(fromScreen?surface.fitsRotated(pr,screen):surface.fits(pr,screen));
    }
    private static final class Interior {
        final PreparedGeometry polygon;final GeoPoint center;final double lat,lon;
        Interior(Polygon p,double[] o,Coordinate c){polygon=PreparedGeometryFactory.prepare(p);lat=o[0];lon=o[1];center=point(c.y+lat,c.x+lon);}
        boolean fitsRotated(Projection pr,android.graphics.Rect r){
            Coordinate[] corners=new Coordinate[5];
            android.graphics.Point p=new android.graphics.Point();
            for (int i=0;i<4;i++) {
                pr.unrotateAndScalePoint(i==0||i==3?r.left:r.right, i<2?r.top:r.bottom,p);
                var ll=pr.fromPixels(p.x,p.y);
                corners[i]=new Coordinate(Math.IEEEremainder(ll.getLongitude()-lon,360),ll.getLatitude()-lat);
            }
            corners[4]=corners[0].copy();
            return polygon.covers(FACTORY.createPolygon(corners));
        }
        boolean fits(Projection pr,android.graphics.Rect r){
            org.osmdroid.api.IGeoPoint a=pr.fromPixels(r.left,r.top),b=pr.fromPixels(r.right,r.bottom);
            double x1=Math.IEEEremainder(a.getLongitude()-lon,360),x2=Math.IEEEremainder(b.getLongitude()-lon,360);
            double y1=a.getLatitude()-lat,y2=b.getLatitude()-lat;
            if(x1>x2||y2>y1)return false;
            return polygon.covers(FACTORY.toGeometry(new Envelope(x1,x2,y1,y2)));
        }
    }
    static ElementLabelGeometry project(Store.SLine line,List<GeoPoint> path,CadUi cad){
        if(path.isEmpty()||line.isLeader())return new ElementLabelGeometry(null,Double.NaN,Double.NaN,false);
        if(line.isCircle())return line.param>0 && !Crs.fromKey(line.crs).geographic?new ElementLabelGeometry(path.get(0),Math.PI*line.param*line.param,2*Math.PI*line.param,true):new ElementLabelGeometry(null,Double.NaN,Double.NaN,false);
        if(line.isArc()&&line.pts.size()>=3){
            double[] a=line.pts.get(0),m=line.pts.get(1),b=line.pts.get(2);
            List<double[]> curve=cad.tessellated(line);
            double length=Crs.fromKey(line.crs).geographic?Geo.length(curve,false):DrawGeo.arcLength(a[0],a[1],m[0],m[1],b[0],b[1]);
            return new ElementLabelGeometry(midpoint(curve),Double.NaN,length,false);
        }
        if(line.isCloud()){
            List<double[]> curve=cad.cloudPath(line);GeoPoint center=interior(curve,new ArrayList<>());
            return new ElementLabelGeometry(center!=null?center:midpoint(curve),Double.NaN,Geo.length(curve,true),true);
        }
        List<double[]> outer=ll(path);boolean closed=line.closed||line.isHatch();
        List<List<double[]>> holes=new ArrayList<>();
        Crs crs=Crs.fromKey(line.crs);
        if (line.isHatch()) for(List<double[]> original:line.islands){
            List<double[]> ring=new ArrayList<>();for(double[] p:original)ring.add(crs.toLatLon(p[0],p[1]));holes.add(ring);
        }
        Interior shape=closed?surface(outer,holes):null;
        double ar=shape!=null?Geo.area(outer):Double.NaN,len=Geo.length(outer,closed);
        for(List<double[]> hole:holes){ar-=Geo.area(hole);len+=Geo.length(hole,true);}
        return new ElementLabelGeometry(shape!=null?shape.center:midpoint(outer),ar,len,closed,shape);
    }
    static ElementLabelGeometry preview(KmzFeature f,List<List<GeoPoint>> lines){
        List<double[]> outer=ll(lines.get(f.start));
        boolean areaShape=f.type==KmzFeature.Type.POLYGON||f.closedLine;
        List<List<double[]>> holes=new ArrayList<>();
        if(f.type==KmzFeature.Type.POLYGON)for(int i=1;i<f.count;i++)holes.add(ll(lines.get(f.start+i)));
        Interior shape=areaShape?surface(outer,holes):null;
        return new ElementLabelGeometry(shape!=null?shape.center:midpoint(outer),shape!=null?f.area:Double.NaN,f.length,areaShape,shape);
    }
    private static List<double[]> ll(List<GeoPoint> p){List<double[]> out=new ArrayList<>(p.size());for(GeoPoint q:p)out.add(new double[]{q.getLatitude(),q.getLongitude()});return out;}
    static GeoPoint midpoint(List<double[]> p){
        if(p.isEmpty())return null;
        if(p.size()==1)return point(p.get(0)[0],p.get(0)[1]);
        double total=0;for(int i=1;i<p.size();i++)total+=Geo.segment(p,i-1);
        if(!Double.isFinite(total))return null;
        double half=total/2;
        for(int i=1;i<p.size();i++){
            double d=Geo.segment(p,i-1);if(d==0)continue;
            if(half<=d){double[] a=p.get(i-1),b=p.get(i);double t=half/d;return point(a[0]+(b[0]-a[0])*t,a[1]+Math.IEEEremainder(b[1]-a[1],360)*t);}
            half-=d;
        }
        return point(p.get(0)[0],p.get(0)[1]);
    }
    static GeoPoint interior(List<double[]> shell,List<List<double[]>> holes){Interior s=surface(shell,holes);return s==null?null:s.center;}
    private static Interior surface(List<double[]> shell,List<List<double[]>> holes){
        if(shell.size()<3)return null;
        double[] origin=shell.get(0);
        // Unwrap relative to the local polygon, including around 180°, without accepting large/polar areas.
        try{
            LinearRing outer=ring(shell,origin);if(outer==null)return null;
            LinearRing[] inner=new LinearRing[holes.size()];
            for(int i=0;i<inner.length;i++){inner[i]=ring(holes.get(i),origin);if(inner[i]==null)return null;}
            Polygon p=FACTORY.createPolygon(outer,inner);
            if(!p.isValid()||p.getArea()<=0)return null;
            Coordinate c=p.getInteriorPoint().getCoordinate();return c!=null?new Interior(p,origin,c):null;
        }catch(IllegalArgumentException|TopologyException ex){return null;}
    }
    private static LinearRing ring(List<double[]> pts,double[] o){
        if(pts.size()<3)return null;
        Coordinate[] out=new Coordinate[pts.size()+1];
        for(int i=0;i<pts.size();i++){
            double[] p=pts.get(i);double x=Math.IEEEremainder(p[1]-o[1],360),y=p[0]-o[0];
            if(!Double.isFinite(x)||!Double.isFinite(y)||Math.abs(x)>10||Math.abs(y)>10||Math.abs(p[0])>=80)return null;
            out[i]=new Coordinate(x,y);
        }
        out[out.length-1]=out[0];
        if(out[out.length-2].equals2D(out[0]))out=java.util.Arrays.copyOf(out,out.length-1);
        return out.length>=4?FACTORY.createLinearRing(out):null;
    }
    private static GeoPoint point(double lat,double lon){return Double.isFinite(lat)&&Double.isFinite(lon)?new GeoPoint(lat,Math.IEEEremainder(lon,360)):null;}
}
