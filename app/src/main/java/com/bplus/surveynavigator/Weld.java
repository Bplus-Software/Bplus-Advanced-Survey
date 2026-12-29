// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** Plan an endpoint weld without mutating the drawing. XY determines fit; recorded Z is never flattened. */
final class Weld {
    static final double LIMIT = .25;
    static final double SAME = 1e-7;
    static final int MAX_PARTS = 512;
    static final class Joint {
        final double[] a,b;
        final double gap;
        Joint(double[] a, double[] b, double gap) { this.a=a; this.b=b; this.gap=gap; }
        boolean zStep() { return a.length>2 && b.length>2 && a[2]!=b[2]; }
    }
    static final class Plan {
        final List<double[]> points = new ArrayList<>();
        final List<Joint> joints = new ArrayList<>();
        boolean closed;
        boolean zIgnored;   // the joints took the earlier elevation instead of keeping a step
        double zLevel=Double.NaN;   // the elevation the ignored joints were set to
    }
    static double gap(Crs crs, double[] a,double[] b) {
        if (!crs.geographic) return Math.hypot(a[0]-b[0],a[1]-b[1]);
        return Geo.segment(Arrays.asList(crs.toLatLon(a[0],a[1]),crs.toLatLon(b[0],b[1])),0);
    }
    private static boolean duplicate(Crs crs, double[] a,double[] b) {
        return gap(crs,a,b)<=SAME && a.length==b.length && (a.length==2 || a[2]==b[2]);
    }
    private static double[] endpoint(List<List<double[]>> p,int e) {
        List<double[]> part=p.get(e/2); return part.get(e%2==0?0:part.size()-1);
    }
    static Plan plan(List<List<double[]>> parts,Crs crs) { return plan(parts,crs,LIMIT,false); }
    /** Each endpoint has at most one mutual match; reject branches, disconnected sets and ties.
     *  ignoreZ welds across an elevation step: the later point takes the earlier elevation, so the result is one level. */
    static Plan plan(List<List<double[]>> parts,Crs crs,double limit,boolean ignoreZ) {
        if (parts.size()<2 || parts.size()>MAX_PARTS) return null;
        int n=parts.size()*2;
        for(List<double[]> p:parts) if(p.size()<2) return null;
        int[] mates=new int[n]; Arrays.fill(mates,-1);
        for(int i=0;i<n;i++) {
            double nearest=Double.POSITIVE_INFINITY;
            for(int j=0;j<n;j++) {
                if(i/2==j/2) continue;
                double d=gap(crs,endpoint(parts,i),endpoint(parts,j));
                if(!Double.isFinite(d) || d>limit || d>nearest+SAME) continue;
                if(d<nearest-SAME) { nearest=d; mates[i]=j; }
                else { nearest=Math.min(nearest,d); mates[i]=-2; }
            }
        }
        int start=0, ends=0;
        for(int i=0;i<n;i++) {
            if(mates[i]==-2 || (mates[i]>=0 && mates[mates[i]]!=i)) return null;
            if(mates[i]<0) { start=i; ends++; }
        }
        if(ends!=0 && ends!=2) return null;
        Plan out=new Plan(); out.closed=ends==0;
        boolean[] used=new boolean[parts.size()]; int count=0, at=start, lastPart=-1;
        do {
            int part=at/2; if(used[part]) return null; used[part]=true; count++;
            List<double[]> seq=parts.get(part); boolean forward=at%2==0;
            for(int k=0;k<seq.size();k++) {
                double[] p=seq.get(forward?k:seq.size()-1-k);
                if(k==0 && !out.points.isEmpty()) {
                    double[] prev=out.points.get(out.points.size()-1);
                    if(ignoreZ && prev.length>2 && p.length>2 && prev[2]!=p[2]) {
                        // Ignore the step: one level at the joint, taken from the part that comes first in the selection.
                        if(lastPart>=0 && part<lastPart) { out.zLevel=p[2]; prev[2]=p[2]; }
                        else { out.zLevel=prev[2]; p=new double[]{p[0],p[1],prev[2]}; }
                        out.zIgnored=true;
                    }
                    if(duplicate(crs,prev,p)) continue;
                }
                out.points.add(p.clone()); lastPart=part;
            }
            int next=mates[at^1];
            if(next>=0) { double[] a=endpoint(parts,at^1), b=endpoint(parts,next); out.joints.add(new Joint(a,b,gap(crs,a,b))); }
            at=next;
        } while(at>=0 && at!=start);
        if(count!=parts.size() || (out.closed && at!=start)) return null;
        if(out.closed && duplicate(crs,out.points.get(0),out.points.get(out.points.size()-1))) out.points.remove(out.points.size()-1);
        // A horizontal backtrack or a two-vertex loop is not a closed CAD path.
        return out.points.size() >= (out.closed?3:2) ? out : null;
    }

    /** Linearize for mixed line/arc welding or Explode. Keep the exact three anchors and sample each half in traversal order. */
    static List<double[]> arc(List<double[]> p) {
        double[] a=p.get(0), m=p.get(1), b=p.get(2);
        double dx=m[0]-a[0],dy=m[1]-a[1],ex=b[0]-a[0],ey=b[1]-a[1];
        double[] c=DrawGeo.circle3(0,0,dx,dy,ex,ey);
        if(c==null) return Arrays.asList(a,m,b);
        double aa=Math.atan2(-c[1],-c[0]), am=Math.atan2(dy-c[1],dx-c[0]), ab=Math.atan2(ey-c[1],ex-c[0]);
        boolean ccw=positive(am-aa)<=positive(ab-aa);
        List<double[]> out=new ArrayList<>(); out.add(a);
        sample(out,a,m,a,c,aa,am,ccw); sample(out,m,b,a,c,am,ab,ccw); return out;
    }
    private static double positive(double a) { double t=2*Math.PI; return (a%t+t)%t; }
    private static void sample(List<double[]> out,double[] a,double[] b,double[] origin,double[] c,double start,double end,boolean ccw) {
        double sweep=ccw?positive(end-start):-positive(start-end);
        int steps=Math.max(1,(int)Math.ceil(Math.abs(sweep)/(Math.PI/36)));
        for(int k=1;k<steps;k++) {
            double t=(double)k/steps, angle=start+sweep*t;
            double x=origin[0]+c[0]+c[2]*Math.cos(angle), y=origin[1]+c[1]+c[2]*Math.sin(angle);
            // Calculated XY samples do not become recorded elevation data. Keep only known Z anchors.
            out.add(new double[]{x,y});
        }
        out.add(b);
    }
    private Weld() {}
}
