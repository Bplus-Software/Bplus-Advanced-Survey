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
    static Plan plan(List<List<double[]>> partsIn,Crs crs,double limit,boolean ignoreZ) {
        // Pieces of an exploded shape repeat their neighbours' vertices, and a duplicate vertex makes a zero-length
        // piece. Those sit on the same point as two other ends, which read as a branch and refused the whole join
        // (Basem, Dec 31: an area exploded to 87 pieces and Join would not take them back). Clean them first.
        List<List<double[]>> parts=new ArrayList<>();
        for(List<double[]> p:partsIn) {
            List<double[]> q=new ArrayList<>();
            for(double[] pt:p) if(q.isEmpty() || !duplicate(crs,q.get(q.size()-1),pt)) q.add(pt);
            if(q.size()>=2) parts.add(q);
        }
        if (parts.size()<2 || parts.size()>MAX_PARTS) return null;
        // Pieces cut from one shape share their vertices exactly, so try the exact weld first: with dense survey
        // vertices the nearest-endpoint match can pair two different vertices and refuse a chain that is perfect
        // (Basem, Dec 31: 86 pieces of his area outline would not join). The tolerance pass still follows.
        Plan euler=planEuler(parts,crs,SAME,ignoreZ);     // one continuous walk through every piece, even at a vertex used twice
        if(euler!=null) return euler;
        Plan exact=planTol(parts,crs,SAME,ignoreZ);
        if(exact!=null) return exact;
        return planTol(parts,crs,limit,ignoreZ);
    }

    /** One path through every piece: the pieces of an exploded shape form a graph, and a shape he drew can pass the
     *  same vertex twice (his area outline does, at two vertices). A walk that uses every piece once is exactly what
     *  Join should give back, so find it (Euler path) instead of demanding each endpoint match one other.
     *  Returns null when the pieces do not form a single walkable path, so the strict chain rules still apply. */
    private static Plan planEuler(List<List<double[]>> parts,Crs crs,double limit,boolean ignoreZ) {
        int n=parts.size(), m=2*n;
        int[] up=new int[m];
        for(int i=0;i<m;i++) up[i]=i;
        for(int i=0;i<m;i++) for(int j=i+1;j<m;j++)
            if(gap(crs,endpoint(parts,i),endpoint(parts,j))<=limit) { int a=root(up,i), b=root(up,j); if(a!=b) up[a]=b; }
        Map<Integer,Integer> ids=new HashMap<>(); int nodes=0; int[] node=new int[m];
        for(int i=0;i<m;i++) { int r=root(up,i); Integer id=ids.get(r); if(id==null) { id=nodes++; ids.put(r,id); } node[i]=id; }
        int[] deg=new int[nodes];
        for(int i=0;i<m;i++) deg[node[i]]++;
        int odd=0, start=0;
        for(int v=0;v<nodes;v++) if(deg[v]%2==1) { odd++; start=v; }
        if(odd!=0 && odd!=2) return null;
        List<List<Integer>> at=new ArrayList<>();
        for(int v=0;v<nodes;v++) at.add(new ArrayList<>());
        for(int p=0;p<n;p++) { at.get(node[2*p]).add(p); at.get(node[2*p+1]).add(p); }
        boolean[] seen=new boolean[n]; Deque<Integer> stack=new ArrayDeque<>(); stack.push(0); seen[0]=true; int count=1;
        while(!stack.isEmpty()) { int p=stack.pop(); for(int e=0;e<2;e++) for(int q:at.get(node[2*p+e])) if(!seen[q]) { seen[q]=true; count++; stack.push(q); } }
        if(count!=n) return null;                       // pieces that do not touch at all
        boolean[] usedEdge=new boolean[n];
        Deque<Integer> stackV=new ArrayDeque<>(); List<Integer> stackE=new ArrayList<>();
        List<Integer> circuit=new ArrayList<>(), arrivedBy=new ArrayList<>();
        stackV.push(start); stackE.add(-1);
        while(!stackV.isEmpty()) {
            int v=stackV.peek(); int pick=-1, end=0;
            for(int p:at.get(v)) if(!usedEdge[p]) { pick=p; end=node[2*p]==v?0:1; break; }
            if(pick<0) { circuit.add(v); arrivedBy.add(stackE.remove(stackE.size()-1)); stackV.pop(); }
            else { usedEdge[pick]=true; stackV.push(node[2*pick+(end==0?1:0)]); stackE.add(pick); }
        }
        Collections.reverse(circuit); Collections.reverse(arrivedBy);
        // walk the circuit: each step is one piece, entered at the endpoint that sits on this node
        Plan out=new Plan(); out.closed=odd==0;
        double[] lastExit=null;
        for(int k=1;k<circuit.size();k++) {
            int p=arrivedBy.get(k), from=circuit.get(k-1);
            boolean forward=node[2*p]==from;
            List<double[]> seq=parts.get(p);
            double[] entry=seq.get(forward?0:seq.size()-1), exit=seq.get(forward?seq.size()-1:0);
            if(lastExit!=null) out.joints.add(new Joint(lastExit,entry,gap(crs,lastExit,entry)));
            lastExit=exit;
            for(int i=0;i<seq.size();i++) {
                double[] pt=seq.get(forward?i:seq.size()-1-i);
                if(!out.points.isEmpty() && duplicate(crs,out.points.get(out.points.size()-1),pt)) continue;
                out.points.add(pt.clone());
            }
        }
        if(out.points.isEmpty()) return null;
        if(out.closed && duplicate(crs,out.points.get(0),out.points.get(out.points.size()-1))) out.points.remove(out.points.size()-1);
        return out.points.size()>=(out.closed?3:2)?out:null;
    }
    private static int root(int[] up,int i) { while(up[i]!=i) { up[i]=up[up[i]]; i=up[i]; } return i; }
    private static Plan planTol(List<List<double[]>> parts,Crs crs,double limit,boolean ignoreZ) {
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
