// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** In-memory inspection index for the original CAD renderer. Never written to the view library. */
final class CadPreviewData {
    final Store drawing;
    final KmzViewLibrary.Scene scene;
    final String mapTag;
    final Map<KmzFeature,String> annotations=new IdentityHashMap<>();
    final Map<KmzFeature,double[]> drawingCoordinates=new IdentityHashMap<>();
    final Set<KmzFeature> blocks=Collections.newSetFromMap(new IdentityHashMap<>());
    final Set<KmzFeature> sampled=Collections.newSetFromMap(new IdentityHashMap<>());
    /** Points whose WGS84 position comes from a coordinate system the app really interprets. */
    final Set<KmzFeature> directionsTrusted=Collections.newSetFromMap(new IdentityHashMap<>());
    final Crs crs;
    final boolean convertedFeet;
    final List<double[]> insertAnchors=new ArrayList<>();

    CadPreviewData(Store drawing,String name,String mapTag,boolean convertedFeet){
        this.drawing=drawing;this.mapTag=mapTag;this.convertedFeet=convertedFeet;crs=Crs.fromKey(drawing.crsKey());
        List<Importer.Pt> points=new ArrayList<>();List<Importer.Line> lines=new ArrayList<>();List<KmzFeature> features=new ArrayList<>();
        for(Store.SPoint p:drawing.points){
            double[] ll=p.latLon();if(!valid(ll))continue;
            // Preserve labels already tied to original drawing text by the CAD reader.
            // Never present a generated sequence ID as source text.
            KmzFeature.Source src=source("dxf-preview-map".equals(mapTag)&&p.cadNameFromDrawingText?p.name:null,p.layer);
            if(p.code!=null&&!p.code.isEmpty())field(src,"code",p.code);
            KmzFeature f=new KmzFeature(KmzFeature.Type.POINT,src,points.size(),1,true,p.hasZ?p.z:Double.NaN,"");
            points.add(new Importer.Pt(p.name,ll[1],ll[0],p.z));features.add(f);drawingCoordinates.put(f,new double[]{p.e,p.n});
            if(Crs.supported(p.crs))directionsTrusted.add(f);
        }
        for(Store.SLine s:drawing.lines){
            Crs crs=Crs.fromKey(s.crs);boolean closed=s.closed||s.isCircle()||s.isCloud()||s.isHatch();
            List<double[]> xy=s.pts;
            if(xy.isEmpty())continue;
            if(s.isLeader()){
                if(s.text!=null&&!s.text.trim().isEmpty()){
                    double[] p=xy.get(xy.size()-1);annotation(points,features,crs.toLatLon(p[0],p[1]),p[0],p[1],s.layer,s.text,s.crs);
                }
                // Leader strokes remain visible as drawing geometry; the text is controlled separately.
                closed=false;
            }
            if(s.isCircle()){
                xy=new ArrayList<>();double[] p=s.pts.get(0);
                if(!Double.isFinite(s.param)||s.param<=0)continue;
                for(int i=0;i<72;i++){
                    double a=i*Math.PI/36,dx=s.param*Math.cos(a),dy=s.param*Math.sin(a);
                    if(crs.geographic){
                        double north=dy/111319.49079327357,east=dx/(111319.49079327357*Math.max(.001,Math.cos(Math.toRadians(p[1]))));
                        xy.add(new double[]{p[0]+east,p[1]+north});
                    }else xy.add(new double[]{p[0]+dx,p[1]+dy});
                }
            }else if(s.isArc()&&xy.size()>=3){
                double[] a=xy.get(0),m=xy.get(1),b=xy.get(2);xy=DrawGeo.arcTessellate(a[0],a[1],m[0],m[1],b[0],b[1]);
            }else if(s.isCloud())xy=DrawGeo.cloudTessellate(xy,s.param!=0?s.param:DrawGeo.CLOUD_BULGE);
            Importer.Line outer=ring(xy,crs,closed);if(outer==null)continue;
            List<Importer.Line> group=new ArrayList<>();group.add(outer);
            boolean complete=!s.isLeader();
            if(s.isHatch())for(List<double[]> hole:s.islands){Importer.Line h=ring(hole,crs,true);if(h!=null)group.add(h);else complete=false;}
            KmzFeature.Source src=source(s.sourceName,s.layer);
            if(s.ltype!=null&&!s.ltype.isEmpty())field(src,"Linetype",s.ltype);
            if(s.hatchPattern!=null&&!s.hatchPattern.isEmpty())field(src,"Hatch pattern",s.hatchPattern);
            KmzFeature f=new KmzFeature(closed?KmzFeature.Type.POLYGON:KmzFeature.Type.LINE,src,lines.size(),group.size(),complete,Double.NaN,"");
            lines.addAll(group);features.add(f);
            if(s.isArc()||s.isCircle()||s.isCloud())sampled.add(f);
        }
        for(Store.SText t:drawing.texts)annotation(points,features,t.latLon(),t.e,t.n,t.layer,t.text,t.crs);
        // A placed block is inspected as a block, not as an independent list of exploded source shapes.
        // Keep the added hit-test index bounded. The original renderer still draws all supported members.
        int[] remaining={45000};
        for(Store.SIns i:drawing.inserts){
            Crs system=Crs.fromKey(i.crs);double[] ll=system.toLatLon(i.e,i.n);if(valid(ll))insertAnchors.add(ll);
            if(remaining[0]<=0)continue;
            List<Importer.Line> group=new ArrayList<>();double rot=Math.toRadians(i.rot);
            if(!blockPaths(group,i.name,system,i.e,i.n,i.sx,i.sy,rot,remaining,0,new HashSet<>())||group.isEmpty())continue;
            KmzFeature f=new KmzFeature(KmzFeature.Type.OUTLINE,source(i.name,null),lines.size(),group.size(),false,Double.NaN,"");
            lines.addAll(group);features.add(f);blocks.add(f);drawingCoordinates.put(f,new double[]{i.e,i.n});
        }
        scene=KmzViewLibrary.transientScene(name,points,lines,features,drawing.points.size(),drawing.lines.size());
    }
    private void annotation(List<Importer.Pt> points,List<KmzFeature> features,double[] ll,double e,double n,String layer,String text,String crsKey){
        if(text==null||text.trim().isEmpty()||!valid(ll))return;
        KmzFeature f=new KmzFeature(KmzFeature.Type.POINT,source(null,layer),points.size(),1,true,Double.NaN,"");
        features.add(f);points.add(new Importer.Pt("",ll[1],ll[0],0));annotations.put(f,text);drawingCoordinates.put(f,new double[]{e,n});
        if(Crs.supported(crsKey))directionsTrusted.add(f);
    }
    private boolean blockPaths(List<Importer.Line> to,String name,Crs crs,double e,double n,double sx,double sy,double rot,int[] remaining,int depth,Set<String> active){
        if(depth>8||!active.add(name))return true;
        Store.SBlk block=drawing.blockDef(name);if(block==null){active.remove(name);return true;}
        double ca=Math.cos(rot),sa=Math.sin(rot);
        for(Store.SLine member:block.members){
            List<double[]> geometry=new ArrayList<>();boolean closed=member.closed||member.isCircle()||member.isHatch();
            if(member.isCircle()&&!member.pts.isEmpty()){
                double[] p=member.pts.get(0);double x=p[0]*sx,y=p[1]*sy,cx=e+x*ca-y*sa,cy=n+x*sa+y*ca;
                double radius=member.param*(Math.abs(sx)+Math.abs(sy))*.5;
                for(int k=0;k<36;k++){
                    double angle=k*Math.PI/18,dx=radius*Math.cos(angle),dy=radius*Math.sin(angle);
                    if(crs.geographic){dy/=111319.49079327357;dx/=111319.49079327357*Math.max(.001,Math.cos(Math.toRadians(cy)));}
                    geometry.add(new double[]{cx+dx,cy+dy});
                }
            }else {
                if(member.pts.size()>remaining[0]){remaining[0]=0;return false;}
                for(double[] p:member.pts){double x=p[0]*sx,y=p[1]*sy;geometry.add(new double[]{e+x*ca-y*sa,n+x*sa+y*ca});}
            }
            remaining[0]-=geometry.size();if(remaining[0]<0)return false;
            Importer.Line part=ring(geometry,crs,closed);if(part!=null)to.add(part);
        }
        for(Store.SIns child:block.inserts){double x=child.e*sx,y=child.n*sy;
            if(!blockPaths(to,child.name,crs,e+x*ca-y*sa,n+x*sa+y*ca,sx*child.sx,sy*child.sy,rot+Math.toRadians(child.rot),remaining,depth+1,active))return false;
        }
        active.remove(name);return true;
    }
    private static KmzFeature.Source source(String name,String layer){
        KmzFeature.Source src=new KmzFeature.Source();src.name=name==null||name.isEmpty()?null:name;
        if(layer!=null&&!layer.isEmpty())field(src,"Layer",layer);
        return src;
    }
    private static void field(KmzFeature.Source src,String key,String value){src.fields.add(new KmzFeature.Field(key,"",value));}
    private static boolean valid(double[] ll){return KmzViewLibrary.valid(ll[1],ll[0]);}
    private static Importer.Line ring(List<double[]> xy,Crs crs,boolean closed){
        Importer.Line out=new Importer.Line();out.closed=closed;
        for(double[] v:xy){double[] ll=crs.toLatLon(v[0],v[1]);if(!valid(ll))return null;out.pts.add(new double[]{ll[1],ll[0]});}
        if(out.pts.size()<(closed?3:2))return null;
        if(closed&&!KmzFeature.ringClosed(out.pts))out.pts.add(out.pts.get(0).clone());
        return out;
    }
}
